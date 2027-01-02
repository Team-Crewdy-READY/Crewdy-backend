package com.ready.toeic.account.application.service;

import com.ready.toeic.global.error.TooManyAttemptsException;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** 비밀번호를 Argon2로 저장하고 맞춰 본다 (D-097) */
@Component
public class PasswordHasher {

    /** 한 번에 약 16MB를 쓴다. 로그인이 몰려도 메모리가 모자라지 않게 이만큼만 함께 계산하고 나머지는 기다린다 (시작 값) */
    static final int MAX_CONCURRENT = 4;
    /** 계산하거나 기다리는 수. Tomcat의 요청 스레드 200개를 로그인이 다 잡으면 상태 확인까지 멈춘다. 절반은 남긴다 (시작 값) */
    static final int MAX_IN_FLIGHT = 100;
    /** 이만큼 기다려도 차례가 오지 않으면 429 (시작 값) */
    private static final Duration MAX_WAIT = Duration.ofSeconds(3);

    private final Semaphore slots = new Semaphore(MAX_CONCURRENT, true);
    final Semaphore inFlight = new Semaphore(MAX_IN_FLIGHT);
    private final PasswordEncoder encoder;
    private final Duration maxWait;
    private final String nobody;

    PasswordHasher() {
        this(Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8(), MAX_WAIT);
    }

    PasswordHasher(PasswordEncoder encoder, Duration maxWait) {
        this.encoder = encoder;
        this.maxWait = maxWait;
        this.nobody = encoder.encode(UUID.randomUUID().toString());
    }

    public String hash(String password) {
        return limited(() -> encode(password));
    }

    /** 인증번호도 이것으로 저장한다. 6자리라 빠른 해시로는 DB를 본 사람이 바로 되찾는다. {@link #limited} 안에서 부른다 */
    String encode(String secret) {
        return encoder.encode(secret);
    }

    /** 계정이나 비밀번호가 없어 해시가 null이어도 똑같이 계산한다. 걸린 시간으로 가입한 이메일인지 드러나지 않는다 (D01). {@link #limited} 안에서 부른다 */
    boolean matches(String password, String hash) {
        return encoder.matches(password, hash == null ? nobody : hash) && hash != null;
    }

    /** 차례가 온 뒤에 계산한다. 기다리는 사람이 많거나 차례가 오지 않으면 아무것도 하지 않고 429를 던진다. 안에서 또 부르면 서로 기다린다 */
    <T> T limited(Supplier<T> work) {
        if (!inFlight.tryAcquire()) {
            throw new TooManyAttemptsException(maxWait);
        }
        try {
            if (!slots.tryAcquire(maxWait.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new TooManyAttemptsException(maxWait);
            }
            try {
                return work.get();
            } finally {
                slots.release();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TooManyAttemptsException(maxWait);
        } finally {
            inFlight.release();
        }
    }
}
