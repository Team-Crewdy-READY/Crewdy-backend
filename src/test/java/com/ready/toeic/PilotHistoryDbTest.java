package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;

import com.ready.toeic.learning.practice.domain.PilotLearnerHistory;
import com.ready.toeic.learning.practice.domain.PilotLearnerHistory.Activity;
import com.ready.toeic.learning.practice.domain.PilotLearnerHistory.PickedReview;
import com.ready.toeic.learning.practice.domain.PilotLearnerRecord.Kind;
import com.ready.toeic.learning.practice.domain.repository.PilotHistoryRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 기록은 모두 지어낸 것이다. 2030-07-01은 월요일이다. 다른 테스트가 남긴 2027년의 기록과 섞이지 않게 멀리 둔다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class PilotHistoryDbTest {

    static final LocalDate MONDAY = LocalDate.of(2030, 7, 1);
    static final LocalTime NOON = LocalTime.NOON;

    @Autowired
    PilotHistoryRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    TestRows rows;
    long account;
    long type;

    @BeforeEach
    void setUp() {
        rows = new TestRows(jdbc);
        account = rows.account();
        type = rows.type();
    }

    @Test
    @DisplayName("[docs#187] 첫 세트의 날과 첫 풀이, 복습, 어휘를 한국 날짜 그대로 읽고 미리 풀기는 읽지 않는다")
    void 기록을_읽는다() {
        long question = answer(MONDAY, LocalTime.MIDNIGHT);
        long review = rows.review(account, question);
        reviewAnswer(review, question, 1, MONDAY.plusDays(1), NOON);
        word(MONDAY.plusDays(2));
        rows.insert("early_practice", "review_id", review, "question_id", question, "attempt_id", TestRows.unique(),
                "choice", "A", "is_correct", true, "answered_at", utc(MONDAY.plusDays(3), NOON));

        PilotLearnerHistory history = only(MONDAY);
        assertThat(history.firstSetDay()).isEqualTo(MONDAY);
        assertThat(history.activities()).containsExactlyInAnyOrder(
                new Activity(Kind.FIRST_ANSWER, instant(MONDAY, LocalTime.MIDNIGHT), question),
                new Activity(Kind.REVIEW, instant(MONDAY.plusDays(1), NOON), null),
                new Activity(Kind.WORD, instant(MONDAY.plusDays(2), NOON), null));
        assertThat(history.pickedReviews()).isEmpty();
    }

    @Test
    @DisplayName("[D-009] 일요일 23:59:59까지 읽고 월요일 00:00:00은 다음 주의 것이다")
    void 주의_경계() {
        answer(MONDAY, NOON);
        long last = answer(MONDAY.plusDays(6), LocalTime.of(23, 59, 59));
        long next = answer(MONDAY.plusDays(7), LocalTime.MIDNIGHT);

        assertThat(questions(only(MONDAY))).contains(last).doesNotContain(next);
        assertThat(questions(only(MONDAY.plusWeeks(1)))).contains(last, next);
    }

    @Test
    @DisplayName("[D-051] 21일째가 그 주에 있는 사람까지 읽고, 그보다 먼저 시작해 셀 것이 없는 사람은 읽지 않는다")
    void 셀_수_있는_사람만_읽는다() {
        answer(MONDAY.minusDays(20), LocalTime.MIDNIGHT);
        assertThat(find(MONDAY)).hasSize(1);

        account = rows.account();
        answer(MONDAY.minusDays(21), LocalTime.of(23, 59, 59));
        answer(MONDAY, NOON);
        assertThat(find(MONDAY)).hasSize(1);
    }

    @Test
    @DisplayName("[docs#187] 세트는 오래전에 만들고 첫 답을 늦게 낸 사람도 읽는다")
    void 첫_답이_늦은_사람도_읽는다() {
        LocalDate setDay = MONDAY.minusDays(30);
        LocalDate answerDay = MONDAY.minusDays(20);
        set(setDay);
        long question = answer(answerDay, LocalTime.MIDNIGHT);

        PilotLearnerHistory history = only(MONDAY);
        assertThat(history.firstSetDay()).isEqualTo(setDay);
        assertThat(questions(history)).containsExactly(question);
    }

    @Test
    @DisplayName("[docs#187] 오래전에 시작한 사람을 복습 때문에 읽어도 첫 답은 처음 것이다")
    void 오래된_첫_답도_읽는다() {
        LocalDate longAgo = MONDAY.minusDays(100);
        long question = answer(longAgo, NOON);
        answer(MONDAY.minusDays(50), NOON);
        pick(rows.review(account, question), question, MONDAY);

        PilotLearnerHistory history = only(MONDAY);
        assertThat(history.firstSetDay()).isEqualTo(longAgo);
        assertThat(history.activities()).containsExactly(new Activity(Kind.FIRST_ANSWER, instant(longAgo, NOON), question));
    }

    @Test
    @DisplayName("[기획안 5-7] 오늘 복습은 고른 그날 낸 답만 잇는다. 전날 23:59:59와 다음 날 00:00:00은 아니다")
    void 고른_그날의_답만_잇는다() {
        LocalDate day = MONDAY.plusDays(2);
        long inTime = pickAnswered(day, day, LocalTime.MIDNIGHT);
        long lastSecond = pickAnswered(day, day, LocalTime.of(23, 59, 59));
        long before = pickAnswered(day, day.minusDays(1), LocalTime.of(23, 59, 59));
        long after = pickAnswered(day, day.plusDays(1), LocalTime.MIDNIGHT);

        assertThat(only(MONDAY).pickedReviews()).containsExactlyInAnyOrder(
                new PickedReview(day, inTime, instant(day, LocalTime.MIDNIGHT)),
                new PickedReview(day, lastSecond, instant(day, LocalTime.of(23, 59, 59))),
                new PickedReview(day, before, null),
                new PickedReview(day, after, null));
    }

    @Test
    @DisplayName("[docs#187] 그 주에 고른 복습만 준다")
    void 그_주의_복습만_준다() {
        long question = answer(MONDAY.minusDays(3), NOON);
        long review = rows.review(account, question);
        pick(review, question, MONDAY.minusDays(1));
        pick(review, question, MONDAY);
        pick(review, question, MONDAY.plusDays(6));
        pick(review, question, MONDAY.plusDays(7));

        assertThat(only(MONDAY).pickedReviews()).extracting(PickedReview::day)
                .containsExactlyInAnyOrder(MONDAY, MONDAY.plusDays(6));
    }

    @Test
    @DisplayName("[docs#187] 세트만 만들고 풀지 않은 사람도 읽고, 팀 계정은 뺀다")
    void 풀지_않은_사람과_팀_계정() {
        set(MONDAY);
        assertThat(only(MONDAY)).isEqualTo(new PilotLearnerHistory(MONDAY, List.of(), List.of()));
        assertThat(repository.findForWeek(MONDAY, Set.of(account))).isEmpty();
    }

    @Test
    @DisplayName("[docs#187] 지난주에 세트만 만든 사람도 7일째가 그 주면 읽는다")
    void 지난주에_세트만_만든_사람도_읽는다() {
        set(MONDAY.minusDays(6));
        assertThat(only(MONDAY).firstSetDay()).isEqualTo(MONDAY.minusDays(6));
    }

    @Test
    @DisplayName("[D-065] 복습이 고친 문제로 넘어가도 고른 때의 문제를 준다")
    void 고른_때의_문제를_준다() {
        long picked = answer(MONDAY.minusDays(3), NOON);
        long review = rows.review(account, picked);
        pick(review, picked, MONDAY);
        jdbc.update("UPDATE review SET question_id = ? WHERE id = ?", rows.question(type, null), review);

        assertThat(only(MONDAY).pickedReviews()).containsExactly(new PickedReview(MONDAY, picked, null));
    }

    @Test
    @DisplayName("[D-051] 그 주보다 앞인 15일째에 한 복습과 어휘도 읽는다")
    void 십오일째의_복습과_어휘도_읽는다() {
        LocalDate day15 = MONDAY.minusDays(6);
        long question = answer(MONDAY.minusDays(20), NOON);
        reviewAnswer(rows.review(account, question), question, 1, day15, NOON);
        word(day15);

        assertThat(only(MONDAY).activities()).contains(
                new Activity(Kind.REVIEW, instant(day15, NOON), null),
                new Activity(Kind.WORD, instant(day15, NOON), null));
    }

    @Test
    @DisplayName("[docs#187] 여러 사람의 기록이 섞이지 않는다")
    void 사람마다_나눈다() {
        long mine = answer(MONDAY, NOON);
        account = rows.account();
        long other = answer(MONDAY.plusDays(1), NOON);

        assertThat(find(MONDAY)).extracting(PilotHistoryDbTest::questions).containsExactlyInAnyOrder(List.of(mine), List.of(other));
    }

    private List<PilotLearnerHistory> find(LocalDate weekStart) {
        return repository.findForWeek(weekStart, Set.of());
    }

    private PilotLearnerHistory only(LocalDate weekStart) {
        List<PilotLearnerHistory> all = find(weekStart);
        assertThat(all).hasSize(1);
        return all.getFirst();
    }

    private static List<Long> questions(PilotLearnerHistory history) {
        return history.activities().stream().map(Activity::questionId).toList();
    }

    private long set(LocalDate day) {
        return rows.insert("study_set", "account_id", account, "study_date", day, "seq",
                rows.count("study_set", "account_id = ? AND study_date = ?", account, day), "requested_count", 10, "picked_by", "RULE");
    }

    /** 그날 세트를 만들어 한 문제를 푼다. 문제 번호를 준다 */
    private long answer(LocalDate day, LocalTime time) {
        long question = rows.question(type, null);
        rows.insert("answer", "account_id", account, "question_id", question,
                "study_item_id", rows.studyItem(set(day), question, type), "choice", "A", "is_correct", true, "level_at", 3,
                "answered_at", utc(day, time));
        return question;
    }

    private void word(LocalDate day) {
        long wordSet = rows.insert("word_set", "account_id", account, "study_date", day);
        rows.insert("word_item", "word_set_id", wordSet, "word_id", rows.word(), "question_kind", "MEANING",
                "switched_to_meaning", false, "choices", "{}", "answer", "A", "choice", "A", "is_correct", true,
                "answered_at", utc(day, NOON));
        // 풀지 않은 단어는 학습한 것이 아니다
        rows.insert("word_item", "word_set_id", wordSet, "word_id", rows.word(), "question_kind", "MEANING",
                "switched_to_meaning", false, "choices", "{}", "answer", "A");
    }

    private void pick(long review, long question, LocalDate day) {
        rows.insert("today_review", "account_id", account, "study_date", day, "review_id", review, "question_id", question, "pick_order", 1);
    }

    private long pickAnswered(LocalDate picked, LocalDate answered, LocalTime time) {
        long question = rows.question(type, null);
        long review = rows.review(account, question);
        pick(review, question, picked);
        reviewAnswer(review, question, 1, answered, time);
        return question;
    }

    private void reviewAnswer(long review, long question, int round, LocalDate day, LocalTime time) {
        rows.insert("review_answer", "review_id", review, "question_id", question, "stage", 1, "round", round,
                "choice", "A", "is_correct", true, "answered_at", utc(day, time));
    }

    private static Instant instant(LocalDate day, LocalTime time) {
        return day.atTime(time).atZone(ZoneId.of("Asia/Seoul")).toInstant();
    }

    private static LocalDateTime utc(LocalDate day, LocalTime time) {
        return LocalDateTime.ofInstant(instant(day, time), ZoneOffset.UTC);
    }
}
