package com.ready.toeic.learning.planning.domain;

/**
 * 한 유형의 기록. 모두 숨긴 문제를 뺀 첫 풀이다.
 *
 * @param solved 정답률을 계산한 문제 수(최근 20문제까지). 추천 이유로 남긴다
 * @param correct 그 가운데 맞힌 수
 * @param totalSolved 지금까지 푼 수. 적게 푼 유형을 고를 때 쓴다
 */
public record TypeRecord(long typeId, String groupCode, int solved, int correct, int totalSolved) {
}
