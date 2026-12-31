package com.ready.toeic.global.security;

import java.time.Duration;

/** 역할과 로그인이 이어지는 시간 (D-098, 시작 값) */
public enum Role {

    LEARNER(Duration.ofDays(14), Duration.ofDays(90)),
    CONTENT_ADMIN(Duration.ofHours(2), Duration.ofHours(12)),
    OPS_ADMIN(Duration.ofHours(2), Duration.ofHours(12));

    /** 쓰지 않으면 끝나는 시간 */
    final Duration idle;
    /** 계속 써도 끝나는 시간 */
    final Duration max;

    Role(Duration idle, Duration max) {
        this.idle = idle;
        this.max = max;
    }
}
