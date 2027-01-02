package com.ready.toeic.learning.practice.application.usecase;

/**
 * 유형 하나의 추천 이유 (D03 「추천 이유」). 세트를 만들 때의 값이라 그날은 바뀌지 않는다.
 *
 * @param count 실제로 담은 문제 수
 * @param solved 정답률을 계산한 문제 수
 * @param correct 그 가운데 맞힌 수
 */
public record Allocation(long typeId, int count, QuestionPick.Reason reason, int solved, int correct) {
}
