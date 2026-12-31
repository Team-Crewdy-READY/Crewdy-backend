package com.ready.toeic.learning.practice.domain;

import com.ready.toeic.learning.practice.domain.PilotLearnerRecord.Activity;
import com.ready.toeic.learning.practice.domain.PilotLearnerRecord.Kind;
import com.ready.toeic.learning.practice.domain.PilotLearnerRecord.TodayReview;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 한 주의 파일럿 지표를 계산한다 (docs의 D03 「파일럿 지표의 합계」, D-051, D-103).
 * 첫날을 1일째로 센다. 관찰이 끝난 날이 그 주에 있는 사람만 넣는다.
 */
public final class PilotMetricCalculator {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final int DIAGNOSIS_PART = 5;
    private static final int DIAGNOSIS_ANSWERS = 20;
    private static final int DIAGNOSIS_LAST_DAY = 7;
    private static final int WEEK3_FIRST_DAY = 15;
    private static final int WEEK3_LAST_DAY = 21;

    private PilotMetricCalculator() {
    }

    /**
     * @param weekStart 계산할 주의 월요일
     * @return 늘 네 줄. 셀 사람이 없으면 0이다 (D-092)
     */
    public static List<PilotMetricTotal> calculate(LocalDate weekStart, Collection<PilotLearnerRecord> learners) {
        if (weekStart.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new IllegalArgumentException("한 주는 월요일에 시작한다: " + weekStart);
        }
        return List.of(
                week3Learning(weekStart, learners),
                initialDiagnosis(weekStart, learners),
                nextDayReturn(weekStart, learners),
                reviewAdherence(weekStart, learners));
    }

    private static PilotMetricTotal week3Learning(LocalDate weekStart, Collection<PilotLearnerRecord> learners) {
        long people = 0;
        long learned = 0;
        for (PilotLearnerRecord learner : learners) {
            Optional<LocalDate> first = firstAnswerDay(learner);
            if (first.isEmpty() || !inWeek(nthDay(first.get(), WEEK3_LAST_DAY), weekStart)) {
                continue;
            }
            people++;
            if (learnedBetween(learner, nthDay(first.get(), WEEK3_FIRST_DAY), nthDay(first.get(), WEEK3_LAST_DAY))) {
                learned++;
            }
        }
        return new PilotMetricTotal(PilotMetric.WEEK3_LEARNING, learned, people, people);
    }

    private static PilotMetricTotal initialDiagnosis(LocalDate weekStart, Collection<PilotLearnerRecord> learners) {
        long people = 0;
        long completed = 0;
        for (PilotLearnerRecord learner : learners) {
            LocalDate first = learner.firstSetDay();
            if (first == null || !inWeek(nthDay(first, DIAGNOSIS_LAST_DAY), weekStart)) {
                continue;
            }
            people++;
            long answers = learner.activities().stream()
                    .filter(activity -> activity.kind() == Kind.FIRST_ANSWER)
                    .filter(activity -> activity.part() != null && activity.part() == DIAGNOSIS_PART)
                    .filter(activity -> between(dayOf(activity.answeredAt()), first, nthDay(first, DIAGNOSIS_LAST_DAY)))
                    .count();
            if (answers >= DIAGNOSIS_ANSWERS) {
                completed++;
            }
        }
        return new PilotMetricTotal(PilotMetric.INITIAL_DIAGNOSIS_COMPLETION, completed, people, people);
    }

    private static PilotMetricTotal nextDayReturn(LocalDate weekStart, Collection<PilotLearnerRecord> learners) {
        long people = 0;
        long returned = 0;
        for (PilotLearnerRecord learner : learners) {
            Optional<LocalDate> next = firstAnswerDay(learner).map(first -> nthDay(first, 2));
            if (next.isEmpty() || !inWeek(next.get(), weekStart)) {
                continue;
            }
            people++;
            if (learnedBetween(learner, next.get(), next.get())) {
                returned++;
            }
        }
        return new PilotMetricTotal(PilotMetric.NEXT_DAY_RETURN, returned, people, people);
    }

    /** 그 주에 푼 수의 합 ÷ 낸 수의 합. 고른 뒤 숨겨진 문제는 뺀다 (기획안 5-7) */
    private static PilotMetricTotal reviewAdherence(LocalDate weekStart, Collection<PilotLearnerRecord> learners) {
        long people = 0;
        long given = 0;
        long answered = 0;
        for (PilotLearnerRecord learner : learners) {
            List<TodayReview> reviews = learner.todayReviews().stream()
                    .filter(review -> !review.hidden() && inWeek(review.day(), weekStart))
                    .toList();
            if (reviews.isEmpty()) {
                continue;
            }
            people++;
            given += reviews.size();
            answered += reviews.stream()
                    .filter(review -> review.answeredAt() != null && dayOf(review.answeredAt()).equals(review.day()))
                    .count();
        }
        return new PilotMetricTotal(PilotMetric.REVIEW_ADHERENCE, answered, given, people);
    }

    /** 첫 답은 문제의 첫 풀이만 본다. 어휘와 복습은 넣지 않는다 */
    private static Optional<LocalDate> firstAnswerDay(PilotLearnerRecord learner) {
        return learner.activities().stream()
                .filter(activity -> activity.kind() == Kind.FIRST_ANSWER)
                .map(Activity::answeredAt)
                .min(Instant::compareTo)
                .map(PilotMetricCalculator::dayOf);
    }

    /** 학습한 날에는 첫 풀이, 정식 복습, 어휘를 넣고 미리 풀기는 뺀다 (기획안 5-7) */
    private static boolean learnedBetween(PilotLearnerRecord learner, LocalDate from, LocalDate to) {
        return learner.activities().stream()
                .filter(activity -> activity.kind() != Kind.EARLY_PRACTICE)
                .anyMatch(activity -> between(dayOf(activity.answeredAt()), from, to));
    }

    private static LocalDate nthDay(LocalDate first, int nth) {
        return first.plusDays(nth - 1L);
    }

    private static boolean inWeek(LocalDate day, LocalDate weekStart) {
        return between(day, weekStart, weekStart.plusDays(6));
    }

    private static boolean between(LocalDate day, LocalDate from, LocalDate to) {
        return !day.isBefore(from) && !day.isAfter(to);
    }

    private static LocalDate dayOf(Instant at) {
        return LocalDate.ofInstant(at, SEOUL);
    }
}
