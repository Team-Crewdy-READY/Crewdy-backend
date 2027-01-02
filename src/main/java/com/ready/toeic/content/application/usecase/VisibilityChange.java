package com.ready.toeic.content.application.usecase;

import java.time.Instant;

/** 문제를 숨기거나(false) 다시 공개한(true) 때. 누가 왜 했는지는 주지 않는다 (D02). */
public record VisibilityChange(long questionId, boolean published, Instant at) {
}
