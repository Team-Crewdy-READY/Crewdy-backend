package com.ready.toeic.learning.practice.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 학습자 한 명의 기록. practice 밖으로 내보내지 않는다 (Crewdy-toeic-docs#163).
 *
 * @param firstSetDay 첫 세트를 만든 날. 없으면 null
 * @param activities 답을 낸 기록 전부. 지난주보다 앞의 것도 있어야 첫날을 알 수 있다
 * @param todayReviews 오늘 세트를 만들 때 고른 복습 (D-065). 나머지 복습은 넣지 않는다
 */
public record PilotLearnerRecord(LocalDate firstSetDay, List<Activity> activities, List<TodayReview> todayReviews) {

    public PilotLearnerRecord {
        activities = List.copyOf(activities);
        todayReviews = List.copyOf(todayReviews);
    }

    public enum Kind { FIRST_ANSWER, REVIEW, EARLY_PRACTICE, WORD }

    /** @param part 문제의 파트. 단어면 null */
    public record Activity(Kind kind, Instant answeredAt, Integer part) {
    }

    /**
     * @param day 고른 날
     * @param answeredAt 정식 복습으로 답을 낸 시각. 안 냈으면 null
     * @param hidden 고른 뒤 숨겨졌는지
     */
    public record TodayReview(LocalDate day, Instant answeredAt, boolean hidden) {
    }
}
