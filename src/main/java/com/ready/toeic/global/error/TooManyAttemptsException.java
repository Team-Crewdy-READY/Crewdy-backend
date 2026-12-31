package com.ready.toeic.global.error;

import java.time.Duration;

/** 너무 많이 실패했거나 너무 자주 청함. 남은 시간은 Retry-After 헤더로 나간다. */
public class TooManyAttemptsException extends BaseException {

    private final Duration retryAfter;

    public TooManyAttemptsException(Duration retryAfter) {
        super(CommonErrorCode.TOO_MANY_ATTEMPTS);
        this.retryAfter = retryAfter;
    }

    /** 올림한 초. 내림하면 화면이 조금 일찍 다시 보내 또 막힌다 */
    long retryAfterSeconds() {
        return Math.max(1, retryAfter.plusNanos(999_999_999).toSeconds());
    }
}
