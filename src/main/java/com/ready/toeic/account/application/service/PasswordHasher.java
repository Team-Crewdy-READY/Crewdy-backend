package com.ready.toeic.account.application.service;

import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** 비밀번호를 Argon2로 저장하고 맞춰 본다 (D-097) */
@Component
public class PasswordHasher {

    /** 한 번에 약 16MB를 쓴다. 로그인이 몰려도 메모리가 모자라지 않게 이만큼만 함께 계산하고 나머지는 기다린다 (시작 값) */
    private static final int MAX_CONCURRENT = 4;

    private final Semaphore slots = new Semaphore(MAX_CONCURRENT);
    private final PasswordEncoder encoder;
    private final String nobody;

    PasswordHasher() {
        this(Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8());
    }

    PasswordHasher(PasswordEncoder encoder) {
        this.encoder = encoder;
        this.nobody = encoder.encode(UUID.randomUUID().toString());
    }

    public String hash(String password) {
        return limited(() -> encoder.encode(password));
    }

    /** 계정이나 비밀번호가 없어 해시가 null이어도 똑같이 계산한다. 걸린 시간으로 가입한 이메일인지 드러나지 않는다 (D01) */
    boolean matches(String password, String hash) {
        return limited(() -> encoder.matches(password, hash == null ? nobody : hash)) && hash != null;
    }

    private <T> T limited(Supplier<T> work) {
        slots.acquireUninterruptibly();
        try {
            return work.get();
        } finally {
            slots.release();
        }
    }
}
