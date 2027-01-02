package com.ready.toeic.account.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ready.toeic.global.error.TooManyAttemptsException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class LoginAttemptsTest {

    static final String EMAIL = "learner@example.com";
    static final String IP = "203.0.113.9";

    final Clock clock = Mockito.mock(Clock.class);
    final LoginAttempts attempts = new LoginAttempts(clock);
    Instant now = Instant.parse("2027-01-13T00:00:00Z");

    @BeforeEach
    void setUp() {
        after(Duration.ZERO);
    }

    @Test
    @DisplayName("[D-098] 5번째로 틀리면 1분, 풀린 뒤 또 5번째는 3분, 그 뒤에도 3분 막는다")
    void 막는_시간이_늘어난다() {
        assertBlocksAtFifth(Duration.ofMinutes(1));
        assertBlocksAtFifth(Duration.ofMinutes(3));
        assertBlocksAtFifth(Duration.ofMinutes(3));
    }

    private void assertBlocksAtFifth(Duration block) {
        for (int i = 1; i <= 4; i++) {
            assertThat(attempts.begin(EMAIL, IP)).isNull();
        }
        assertThat(attempts.begin(EMAIL, IP)).isEqualTo(block);
        after(block.minusMillis(1));
        assertBlocked();
        after(Duration.ofMillis(1));
    }

    @Test
    @DisplayName("[D-098] 막힌 동안 다시 눌러도 시간이 늘지 않는다")
    void 막힌_시간은_늘지_않는다() {
        fail(5);
        after(Duration.ofSeconds(59));
        assertBlocked();
        assertBlocked();
        after(Duration.ofSeconds(1));
        assertThat(attempts.begin(EMAIL, IP)).isNull();
    }

    @Test
    @DisplayName("[D-098] 마지막으로 틀린 지 10분이 지나거나 성공하면 처음부터 센다")
    void 처음부터_센다() {
        fail(4);
        after(Duration.ofMinutes(10).minusMillis(1));
        assertThat(attempts.begin(EMAIL, IP)).isEqualTo(Duration.ofMinutes(1));

        after(Duration.ofMinutes(10));
        fail(4);
        assertThat(attempts.begin(EMAIL, IP)).isEqualTo(Duration.ofMinutes(1));

        after(Duration.ofMinutes(1));
        attempts.begin(EMAIL, IP);
        attempts.succeed(EMAIL, IP);
        fail(4);
        assertThat(attempts.begin(EMAIL, IP)).isEqualTo(Duration.ofMinutes(1));
    }

    @Test
    @DisplayName("[개발규칙 5장] 이메일이나 IP가 다르면 따로 센다")
    void 이메일과_IP마다_센다() {
        fail(5);
        assertThat(attempts.begin("other@example.com", IP)).isNull();
        assertThat(attempts.begin(EMAIL, "203.0.113.10")).isNull();
        assertBlocked();
    }

    @Test
    @DisplayName("[D-098] 동시에 30번 보내도 비밀번호를 5번까지만 본다")
    void 동시에_보내도_5번이다() throws Exception {
        Callable<Duration> attempt = () -> attempts.begin(EMAIL, IP);
        int passed = 0;
        try (ExecutorService pool = Executors.newFixedThreadPool(30)) {
            List<Callable<Duration>> all = new ArrayList<>();
            for (int i = 0; i < 30; i++) {
                all.add(attempt);
            }
            for (Future<Duration> result : pool.invokeAll(all)) {
                try {
                    result.get();
                    passed++;
                } catch (ExecutionException e) {
                    assertThat(e.getCause()).isInstanceOf(TooManyAttemptsException.class);
                }
            }
        }
        assertThat(passed).isEqualTo(5);
    }

    @Test
    @DisplayName("[D-098] 처음이 아니라 마지막으로 틀린 때부터 10분을 센다")
    void 마지막으로_틀린_때부터_센다() {
        fail(1);
        after(Duration.ofMinutes(6));
        fail(3);
        after(Duration.ofMinutes(6));
        assertThat(attempts.begin(EMAIL, IP)).isEqualTo(Duration.ofMinutes(1));
    }

    @Test
    @DisplayName("[D-098] 성공해도 같은 IP의 다른 이메일과 같은 이메일의 다른 IP는 지우지 않는다")
    void 성공은_자기_것만_지운다() {
        fail(4);
        attempts.begin("other@example.com", IP);
        attempts.succeed("other@example.com", IP);
        attempts.begin(EMAIL, "203.0.113.10");
        attempts.succeed(EMAIL, "203.0.113.10");
        assertThat(attempts.begin(EMAIL, IP)).isEqualTo(Duration.ofMinutes(1));
    }

    @Test
    @DisplayName("[D-098] 비밀번호를 다시 정하면 그 이메일만 모든 IP에서 풀리고 처음부터 센다")
    void 다시_정하면_풀린다() {
        fail(5);
        for (int i = 0; i < 5; i++) {
            attempts.begin(EMAIL, "203.0.113.10");
            attempts.begin("other@example.com", IP);
        }
        attempts.forget(EMAIL);
        fail(4);
        assertThat(attempts.begin(EMAIL, IP)).isEqualTo(Duration.ofMinutes(1));
        assertThat(attempts.begin(EMAIL, "203.0.113.10")).isNull();
        assertThatThrownBy(() -> attempts.begin("other@example.com", IP)).isInstanceOf(TooManyAttemptsException.class);
    }

    @Test
    @DisplayName("[개발규칙 5장] 한 IP에서는 지난 10분에 100번까지 받고, 막힌 요청은 세지 않으며, 다른 IP는 따로 센다")
    void IP마다_100번까지다() {
        attempts.countFrom(IP);
        after(Duration.ofMinutes(4));
        for (int i = 0; i < 99; i++) {
            attempts.countFrom(IP);
        }
        assertIpBlocked();
        attempts.countFrom("203.0.113.10");
        after(Duration.ofMinutes(6).minusMillis(1));
        assertIpBlocked();
        // 첫 번째만 10분이 지나 한 자리가 난다
        after(Duration.ofMillis(1));
        attempts.countFrom(IP);
        assertIpBlocked();
        after(Duration.ofMinutes(4));
        attempts.countFrom(IP);
    }

    @Test
    @DisplayName("[개발규칙 5장] 10분이 지난 IP는 메모리에 남기지 않는다")
    void 오래된_IP는_지운다() {
        attempts.countFrom(IP);
        after(Duration.ofMinutes(10));
        attempts.countFrom("203.0.113.10");
        assertThat(attempts.byIp).containsOnlyKeys("203.0.113.10");
    }

    @Test
    @DisplayName("[개발규칙 5장] 로그인에 성공해도 IP의 횟수는 지우지 않는다")
    void 성공해도_IP의_횟수는_남는다() {
        for (int i = 0; i < 100; i++) {
            attempts.countFrom(IP);
            attempts.begin(EMAIL, IP);
            attempts.succeed(EMAIL, IP);
        }
        assertIpBlocked();
    }

    @Test
    @DisplayName("[개발규칙 5장] 한 IP에서 동시에 150번 보내도 100번만 받는다")
    void 동시에_보내도_100번이다() throws Exception {
        int passed = 0;
        try (ExecutorService pool = Executors.newFixedThreadPool(30)) {
            List<Callable<Void>> all = Collections.nCopies(150, () -> {
                attempts.countFrom(IP);
                return null;
            });
            for (Future<Void> result : pool.invokeAll(all)) {
                try {
                    result.get();
                    passed++;
                } catch (ExecutionException e) {
                    assertThat(e.getCause()).isInstanceOf(TooManyAttemptsException.class);
                }
            }
        }
        assertThat(passed).isEqualTo(100);
    }

    private void assertIpBlocked() {
        assertThatThrownBy(() -> attempts.countFrom(IP)).isInstanceOf(TooManyAttemptsException.class);
    }

    private void fail(int times) {
        for (int i = 0; i < times; i++) {
            attempts.begin(EMAIL, IP);
        }
    }

    private void assertBlocked() {
        assertThatThrownBy(() -> attempts.begin(EMAIL, IP)).isInstanceOf(TooManyAttemptsException.class);
    }

    private void after(Duration time) {
        now = now.plus(time);
        Mockito.when(clock.instant()).thenReturn(now);
    }
}
