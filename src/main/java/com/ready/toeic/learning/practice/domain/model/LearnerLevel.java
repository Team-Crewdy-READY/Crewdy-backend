package com.ready.toeic.learning.practice.domain.model;

import java.time.Instant;

/** 한 학습자의 파트마다 하나인 수준 */
public record LearnerLevel(long accountId, int part, int level, Instant leveledAt) {
}
