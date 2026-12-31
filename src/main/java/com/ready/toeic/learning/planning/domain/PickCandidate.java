package com.ready.toeic.learning.planning.domain;

/**
 * 고를 수 있는 안 푼 문제. 이미 푼 문제와 숨긴 문제를 빼는 일은 부르는 쪽이 한다.
 *
 * @param conceptId 개념 목록이 정해지기 전에는 비어 있다
 */
public record PickCandidate(long questionId, long typeId, int difficulty, Long conceptId) {
}
