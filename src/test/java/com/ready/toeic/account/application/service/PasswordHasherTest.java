package com.ready.toeic.account.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ready.toeic.global.error.TooManyAttemptsException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mockito.Mockito;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Timeout(30)
class PasswordHasherTest {

    final PasswordEncoder encoder = Mockito.spy(Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8());
    final PasswordHasher passwords = new PasswordHasher(encoder, Duration.ofSeconds(3));

    @Test
    @DisplayName("[D01] 계정이나 비밀번호가 없어도 똑같이 한 번 계산하고 틀렸다고 한다")
    void 없는_계정도_계산한다() {
        assertThat(passwords.matches("made-up", null)).isFalse();
        Mockito.verify(encoder).matches(Mockito.eq("made-up"), Mockito.startsWith("$argon2id$"));
    }

    @Test
    @DisplayName("[D-097] Argon2로 저장하고, 72바이트가 넘는 한글 비밀번호도 끝까지 견준다")
    void 긴_한글도_견준다() {
        String hash = passwords.hash("가".repeat(64));
        assertThat(hash).startsWith("$argon2id$").doesNotContain("가");
        assertThat(passwords.matches("가".repeat(64), hash)).isTrue();
        assertThat(passwords.matches("가".repeat(63) + "나", hash)).isFalse();
    }

    @Test
    @DisplayName("[docs#171] 함께 계산하는 것은 4개이고, 차례가 오지 않으면 계산하지 않고 429다. 끝나면 다시 받는다")
    void 네_개만_함께_계산한다() throws Exception {
        assertThat(PasswordHasher.MAX_CONCURRENT).isEqualTo(4);
        PasswordHasher impatient = new PasswordHasher(encoder, Duration.ofMillis(50));
        try (Busy busy = new Busy(impatient, PasswordHasher.MAX_CONCURRENT)) {
            busy.working.await();
            assertThatThrownBy(() -> impatient.limited(() -> "계산함")).isInstanceOf(TooManyAttemptsException.class);
        }
        assertThat(impatient.limited(() -> "계산함")).isEqualTo("계산함");
        assertThat(impatient.inFlight.availablePermits()).isEqualTo(PasswordHasher.MAX_IN_FLIGHT);
    }

    @Test
    @DisplayName("[docs#171] 기다리는 수가 차면 기다리지 않고 바로 429다")
    void 기다리는_수에_상한이_있다() throws Exception {
        assertThat(PasswordHasher.MAX_IN_FLIGHT).isEqualTo(100);   // Tomcat의 요청 스레드 200개보다 적어야 한다
        PasswordHasher patient = new PasswordHasher(encoder, Duration.ofMinutes(1));
        try (Busy busy = new Busy(patient, PasswordHasher.MAX_IN_FLIGHT)) {
            busy.working.await();
            while (patient.inFlight.availablePermits() > 0) {
                Thread.sleep(5);
            }
            assertThatThrownBy(() -> patient.limited(() -> "계산함")).isInstanceOf(TooManyAttemptsException.class);
        }
    }

    @Test
    @DisplayName("[API 1-6] 몰려서 거절할 때 다시 하라고 알리는 시간은 3초다")
    void 기다리는_시간은_3초다() throws Exception {
        PasswordHasher real = new PasswordHasher();
        real.inFlight.acquire(PasswordHasher.MAX_IN_FLIGHT);
        assertThatThrownBy(() -> real.limited(() -> "계산함")).isInstanceOf(TooManyAttemptsException.class)
                .hasFieldOrPropertyWithValue("retryAfter", Duration.ofSeconds(3));
    }

    /** 닫을 때까지 끝나지 않는 계산을 함께 보낸다 */
    static class Busy implements AutoCloseable {

        final CountDownLatch working = new CountDownLatch(PasswordHasher.MAX_CONCURRENT);
        private final CountDownLatch done = new CountDownLatch(1);
        private final ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
        private final List<Future<Boolean>> works;

        Busy(PasswordHasher passwords, int count) {
            works = IntStream.range(0, count).mapToObj(i -> pool.submit(() -> passwords.limited(() -> {
                working.countDown();
                try {
                    return done.await(20, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
            }))).toList();
        }

        @Override
        public void close() throws Exception {
            done.countDown();
            for (Future<Boolean> work : works) {
                assertThat(work.get()).isTrue();
            }
            pool.close();
        }
    }
}
