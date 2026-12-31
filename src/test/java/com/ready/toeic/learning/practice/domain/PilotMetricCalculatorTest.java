package com.ready.toeic.learning.practice.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ready.toeic.learning.practice.domain.PilotLearnerRecord.Activity;
import com.ready.toeic.learning.practice.domain.PilotLearnerRecord.Kind;
import com.ready.toeic.learning.practice.domain.PilotLearnerRecord.TodayReview;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/** 기록은 모두 지어낸 것이다. 2027-02-01은 월요일이다. */
class PilotMetricCalculatorTest {

    static final LocalDate MONDAY = LocalDate.of(2027, 2, 1);
    static final LocalDate SUNDAY = MONDAY.plusDays(6);

    @Test
    @DisplayName("[D-092] 셀 사람이 없던 주에도 0으로 네 줄을 준다")
    void 기록이_없으면_0으로_네_줄이다() {
        assertThat(PilotMetricCalculator.calculate(MONDAY, List.of())).containsExactly(
                new PilotMetricTotal(PilotMetric.WEEK3_LEARNING, 0, 0, 0),
                new PilotMetricTotal(PilotMetric.INITIAL_DIAGNOSIS_COMPLETION, 0, 0, 0),
                new PilotMetricTotal(PilotMetric.NEXT_DAY_RETURN, 0, 0, 0),
                new PilotMetricTotal(PilotMetric.REVIEW_ADHERENCE, 0, 0, 0));
    }

    @Test
    @DisplayName("[D-087] 월요일이 아닌 날로는 계산하지 않는다")
    void 월요일이_아니면_거절한다() {
        assertThatThrownBy(() -> PilotMetricCalculator.calculate(MONDAY.plusDays(1), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest(name = "{0}일째에 학습 → 분자 {1}")
    @CsvSource({"14, 0", "15, 1", "21, 1", "22, 0"})
    @DisplayName("[D-051] 3주차 학습은 15~21일째에 학습한 사람만 센다")
    void 십오일째부터_이십일일째까지_센다(int nth, int expected) {
        LocalDate first = SUNDAY.minusDays(20);
        var learner = learner(first, answer(first, 5), answer(first.plusDays(nth - 1L), 5));
        assertThat(total(PilotMetric.WEEK3_LEARNING, learner)).isEqualTo(new PilotMetricTotal(PilotMetric.WEEK3_LEARNING, expected, 1, 1));
    }

    @ParameterizedTest(name = "21일째가 월요일에서 {0}일 뒤 → 분모 {1}")
    @CsvSource({"-1, 0", "0, 1", "6, 1", "7, 0"})
    @DisplayName("[D-087] 3주차 학습은 21일째가 있는 주에 넣는다")
    void 이십일일째가_있는_주에_넣는다(int offset, int expected) {
        LocalDate first = MONDAY.plusDays(offset).minusDays(20);
        assertThat(total(PilotMetric.WEEK3_LEARNING, learner(first, answer(first, 5))).denominator()).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0} → 분자 {1}")
    @CsvSource({"FIRST_ANSWER, 1", "REVIEW, 1", "WORD, 1", "EARLY_PRACTICE, 0"})
    @DisplayName("[5-7] 다음 날 복습이나 어휘만 해도 돌아온 것이고 미리 풀기만 하면 아니다")
    void 미리_풀기는_학습한_날이_아니다(Kind kind, int expected) {
        var learner = learner(MONDAY, answer(MONDAY, 5), activity(kind, MONDAY.plusDays(1), 5));
        assertThat(total(PilotMetric.NEXT_DAY_RETURN, learner)).isEqualTo(new PilotMetricTotal(PilotMetric.NEXT_DAY_RETURN, expected, 1, 1));
    }

    @Test
    @DisplayName("[D-087] 다음 날이 아니라 이틀 뒤에 오면 돌아온 것이 아니다")
    void 이틀_뒤는_세지_않는다() {
        var learner = learner(MONDAY, answer(MONDAY, 5), answer(MONDAY.plusDays(2), 5));
        assertThat(total(PilotMetric.NEXT_DAY_RETURN, learner)).isEqualTo(new PilotMetricTotal(PilotMetric.NEXT_DAY_RETURN, 0, 1, 1));
    }

    @Test
    @DisplayName("[#187] 어휘를 먼저 했어도 첫 답은 문제의 첫 풀이부터 센다")
    void 어휘는_첫_답이_아니다() {
        var onlyWord = learner(null, activity(Kind.WORD, MONDAY, null));
        assertThat(total(PilotMetric.NEXT_DAY_RETURN, onlyWord).denominator()).isZero();

        var wordFirst = learner(MONDAY, activity(Kind.WORD, MONDAY, null), answer(MONDAY.plusDays(1), 5), answer(MONDAY.plusDays(2), 5));
        assertThat(total(PilotMetric.NEXT_DAY_RETURN, wordFirst).numerator()).isEqualTo(1);

        // 첫날을 어휘를 한 월요일로 잘못 잡으면 화요일 풀이 때문에 분자가 1이 된다
        var neverReturned = learner(MONDAY, activity(Kind.WORD, MONDAY, null), answer(MONDAY.plusDays(1), 5));
        assertThat(total(PilotMetric.NEXT_DAY_RETURN, neverReturned)).isEqualTo(new PilotMetricTotal(PilotMetric.NEXT_DAY_RETURN, 0, 1, 1));
    }

    @Test
    @DisplayName("[D-009] 일요일 23:59:59와 월요일 00:00:00(KST)의 첫 답은 다른 주에 들어간다")
    void 한국_시각의_자정으로_주를_나눈다() {
        LocalDate saturday = SUNDAY.minusDays(1);
        // 다음 날이 일요일이면 이번 주, 월요일이면 다음 주다
        var saturdayLast = learner(saturday, new Activity(Kind.FIRST_ANSWER, at(saturday, "23:59:59"), 5));
        var sundayFirst = learner(SUNDAY, new Activity(Kind.FIRST_ANSWER, at(SUNDAY, "00:00:00"), 5));
        assertThat(total(PilotMetric.NEXT_DAY_RETURN, saturdayLast).denominator()).isEqualTo(1);
        assertThat(total(PilotMetric.NEXT_DAY_RETURN, sundayFirst).denominator()).isZero();
        assertThat(total(SUNDAY.plusDays(1), PilotMetric.NEXT_DAY_RETURN, sundayFirst).denominator()).isEqualTo(1);
    }

    @ParameterizedTest(name = "20번째 문제를 {0}일째에 → 분자 {1}")
    @CsvSource({"7, 1", "8, 0"})
    @DisplayName("[D-087] 첫 진단은 첫 세트를 만든 날부터 7일째까지 20문제를 채워야 한다")
    void 여덟일째에_채우면_세지_않는다(int nth, int expected) {
        LocalDate first = SUNDAY.minusDays(6);
        var learner = learner(first, concat(answers(19, first, 5), answers(1, first.plusDays(nth - 1L), 5)));
        assertThat(total(PilotMetric.INITIAL_DIAGNOSIS_COMPLETION, learner))
                .isEqualTo(new PilotMetricTotal(PilotMetric.INITIAL_DIAGNOSIS_COMPLETION, expected, 1, 1));
    }

    @ParameterizedTest(name = "Part 5 {0}문제, Part 7 {1}문제 → 분자 {2}")
    @CsvSource({"19, 0, 0", "20, 0, 1", "0, 20, 0", "19, 20, 0"})
    @DisplayName("[D-103] 첫 진단은 Part 5만 센다")
    void 첫_진단은_파트_5만_센다(int part5, int part7, int expected) {
        var learner = learner(MONDAY, concat(answers(part5, MONDAY, 5), answers(part7, MONDAY, 7)));
        assertThat(total(PilotMetric.INITIAL_DIAGNOSIS_COMPLETION, learner).numerator()).isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(names = {"REVIEW", "EARLY_PRACTICE"})
    @DisplayName("[5-7] 복습과 미리 풀기는 첫 진단 20문제에 넣지 않는다")
    void 다시_푼_것은_첫_진단에_넣지_않는다(Kind kind) {
        var learner = learner(MONDAY, concat(answers(19, MONDAY, 5), new Activity[] {activity(kind, MONDAY.plusDays(1), 5)}));
        assertThat(total(PilotMetric.INITIAL_DIAGNOSIS_COMPLETION, learner).numerator()).isZero();
    }

    @ParameterizedTest(name = "7일째가 월요일에서 {0}일 뒤 → 분모 {1}")
    @CsvSource({"-1, 0", "0, 1", "6, 1", "7, 0"})
    @DisplayName("[D-087] 첫 진단은 7일째가 있는 주에 넣는다")
    void 칠일째가_있는_주에_넣는다(int offset, int expected) {
        LocalDate first = MONDAY.plusDays(offset).minusDays(6);
        assertThat(total(PilotMetric.INITIAL_DIAGNOSIS_COMPLETION, learner(first)).denominator()).isEqualTo(expected);
    }

    @Test
    @DisplayName("[D-087] 세트만 만들고 답을 내지 않은 사람도 첫 진단의 분모에 든다")
    void 답이_없어도_분모에_든다() {
        assertThat(total(PilotMetric.INITIAL_DIAGNOSIS_COMPLETION, learner(MONDAY)))
                .isEqualTo(new PilotMetricTotal(PilotMetric.INITIAL_DIAGNOSIS_COMPLETION, 0, 1, 1));
    }

    @Test
    @DisplayName("[5-7] 복습 이행률은 그날 푼 것만 세고, 숨겨진 것과 다른 주의 것은 뺀다")
    void 복습은_고른_날에_푼_것만_센다() {
        var learner = new PilotLearnerRecord(null, List.of(), List.of(
                new TodayReview(MONDAY, at(MONDAY, "23:59:59"), false),
                new TodayReview(MONDAY, at(MONDAY.plusDays(1), "00:00:00"), false),
                new TodayReview(MONDAY, null, false),
                new TodayReview(MONDAY, at(MONDAY, "10:00:00"), true),
                new TodayReview(SUNDAY, at(SUNDAY, "10:00:00"), false),
                new TodayReview(MONDAY.minusDays(1), at(MONDAY.minusDays(1), "10:00:00"), false),
                new TodayReview(SUNDAY.plusDays(1), at(SUNDAY.plusDays(1), "10:00:00"), false)));
        assertThat(total(PilotMetric.REVIEW_ADHERENCE, learner)).isEqualTo(new PilotMetricTotal(PilotMetric.REVIEW_ADHERENCE, 2, 4, 1));
    }

    @Test
    @DisplayName("[5-7] 낸 복습이 모두 숨겨졌으면 분모와 사람 수에 넣지 않는다")
    void 모두_숨겨지면_세지_않는다() {
        var learner = new PilotLearnerRecord(null, List.of(), List.of(new TodayReview(MONDAY, at(MONDAY, "10:00:00"), true)));
        assertThat(total(PilotMetric.REVIEW_ADHERENCE, learner)).isEqualTo(new PilotMetricTotal(PilotMetric.REVIEW_ADHERENCE, 0, 0, 0));
    }

    @Test
    @DisplayName("[#187] 여러 사람의 복습은 문제 수로 더하고 사람 수는 따로 센다")
    void 여러_사람을_더한다() {
        var all = new PilotLearnerRecord(null, List.of(), IntStream.range(0, 5)
                .mapToObj(i -> new TodayReview(MONDAY, at(MONDAY, "10:00:00"), false)).toList());
        var none = new PilotLearnerRecord(null, List.of(), List.of(new TodayReview(MONDAY, null, false)));
        assertThat(total(PilotMetric.REVIEW_ADHERENCE, all, none)).isEqualTo(new PilotMetricTotal(PilotMetric.REVIEW_ADHERENCE, 5, 6, 2));
    }

    private static PilotMetricTotal total(PilotMetric metric, PilotLearnerRecord... learners) {
        return total(MONDAY, metric, learners);
    }

    private static PilotMetricTotal total(LocalDate weekStart, PilotMetric metric, PilotLearnerRecord... learners) {
        return PilotMetricCalculator.calculate(weekStart, List.of(learners)).stream()
                .filter(total -> total.metric() == metric).findFirst().orElseThrow();
    }

    private static PilotLearnerRecord learner(LocalDate firstSetDay, Activity... activities) {
        return new PilotLearnerRecord(firstSetDay, List.of(activities), List.of());
    }

    private static Activity answer(LocalDate day, int part) {
        return activity(Kind.FIRST_ANSWER, day, part);
    }

    private static Activity activity(Kind kind, LocalDate day, Integer part) {
        return new Activity(kind, at(day, "10:00:00"), part);
    }

    private static Activity[] answers(int count, LocalDate day, int part) {
        return IntStream.range(0, count).mapToObj(i -> answer(day, part)).toArray(Activity[]::new);
    }

    private static Activity[] concat(Activity[] first, Activity[] second) {
        return Stream.concat(Stream.of(first), Stream.of(second)).toArray(Activity[]::new);
    }

    private static Instant at(LocalDate day, String time) {
        return day.atTime(LocalTime.parse(time)).atZone(ZoneId.of("Asia/Seoul")).toInstant();
    }
}
