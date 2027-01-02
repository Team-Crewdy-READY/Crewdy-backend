package com.ready.toeic.learning.practice.domain;

import com.ready.toeic.learning.practice.domain.PilotLearnerRecord.Kind;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 학습자 한 명의 기록 가운데 practice의 표에 있는 것. 문제의 파트와 숨김은 content에 물어 붙인다.
 * 계정 번호를 담지 않고, practice 밖으로 내보내지 않는다 (docs#163).
 *
 * @param firstSetDay 첫 세트를 만든 날. 없으면 null
 * @param activities 첫 풀이, 정식 복습, 어휘. 미리 풀기는 지표에 쓰지 않아 읽지 않는다
 * @param pickedReviews 계산할 주에 고른 오늘 복습
 */
public record PilotLearnerHistory(LocalDate firstSetDay, List<Activity> activities, List<PickedReview> pickedReviews) {

    public PilotLearnerHistory {
        activities = List.copyOf(activities);
        pickedReviews = List.copyOf(pickedReviews);
    }

    /** @param questionId 첫 풀이의 문제. 나머지는 파트를 보지 않아 null */
    public record Activity(Kind kind, Instant answeredAt, Long questionId) {
    }

    /**
     * @param day 고른 날
     * @param questionId 고른 때의 문제. 고친 문제로 넘어가도 바뀌지 않는다 (D-065)
     * @param answeredAt 고른 그날 낸 답의 시각. 그날 안 냈으면 null
     */
    public record PickedReview(LocalDate day, long questionId, Instant answeredAt) {
    }
}
