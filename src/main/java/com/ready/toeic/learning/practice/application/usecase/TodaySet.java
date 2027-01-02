package com.ready.toeic.learning.practice.application.usecase;

import java.time.LocalDate;
import java.util.List;

/**
 * 세트 하나. 답을 낸 문제의 채점 결과는 답 제출을 만들 때 더한다 (docs#174).
 *
 * @param setId 넣을 문제가 없어 저장하지 않은 자유 학습과 짧은 진단이면 null
 * @param level 그 파트의 지금 수준
 * @param pickedBy RULE, FREE, DIAGNOSIS, AI
 * @param items 푸는 순서대로. 안 푼 문제가 숨겨지면 빠진다
 */
public record TodaySet(Long setId, LocalDate day, int level, int requestedCount, String pickedBy,
        List<Item> items, List<Allocation> typeReasons) {

    /** @param excluded 푼 뒤에 숨겨져 채점에서 뺀 문제인지 (D-042) */
    public record Item(long itemId, QuestionContent question, boolean excluded) {
    }
}
