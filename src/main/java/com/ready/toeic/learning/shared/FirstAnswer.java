package com.ready.toeic.learning.shared;

import java.time.Instant;

/**
 * 문제 하나의 첫 풀이. 복습과 미리 풀기는 넣지 않는다 (기획안 5-3).
 *
 * @param id 기록 번호. 시각이 같으면 큰 것이 최근이다
 * @param typeId 문제의 지금 유형
 * @param correct "모르겠어요"는 false다 (D-047)
 * @param hidden 문제가 지금 숨겨져 있는지
 * @param elapsedMs 푼 시간. 재지 못했으면 null
 * @param cause 틀린 원인. 학습자가 고른 원인이 있으면 그 값이다. 맞혔거나 "모르겠어요"면 null
 */
public record FirstAnswer(long id, long typeId, Instant answeredAt, boolean correct, boolean hidden, Long elapsedMs, String cause) {
}
