package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.ready.toeic.learning.practice.application.usecase.Allocation;
import com.ready.toeic.learning.practice.application.usecase.QuestionPick;
import com.ready.toeic.learning.practice.application.usecase.QuestionPick.Reason;
import com.ready.toeic.learning.practice.application.usecase.StudySetUseCase;
import com.ready.toeic.learning.practice.application.usecase.TodaySet;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/** 기록은 모두 지어낸 것이다. 저장이 실제로 커밋되고 되돌려지는지 보려고 테스트에 트랜잭션을 걸지 않는다. */
@Import({TestcontainersConfiguration.class, FakeQuestions.class})
@SpringBootTest
class StudySetDbTest {

    static final LocalDate DAY = TestRows.DAY;

    @Autowired
    StudySetUseCase studySets;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transaction;

    @Autowired
    Clock clock;

    TestRows rows;
    long account;
    long type;
    long q1;
    long q2;
    long q3;

    @BeforeEach
    void setUp() {
        rows = new TestRows(jdbc);
        account = rows.account();
        type = rows.type();
        q1 = rows.question(type, null);
        q2 = rows.question(type, null);
        q3 = rows.question(type, null);
    }

    @Test
    @DisplayName("[I04] 받은 순서와 고른 때의 값, 추천 이유, 규칙 버전을 그대로 저장하고 다시 열어도 같다")
    void 그대로_저장한다() {
        List<Allocation> reasons = List.of(new Allocation(type, 3, Reason.LOW_ACCURACY, 10, 4));
        TodaySet opened = transaction.execute(s -> studySets.openToday(account, DAY, 5, 800, 20, List.of(
                new QuestionPick(q3, type, 1, null, Reason.LOW_ACCURACY),
                new QuestionPick(q1, type, 4, 12L, Reason.LESS_SOLVED),
                new QuestionPick(q2, type, 5, null, Reason.LEARNER_CHOICE)), reasons, "rule-7"));

        assertThat(questionIds(opened)).containsExactly(q3, q1, q2);
        assertThat(opened.items()).allSatisfy(item -> {
            assertThat(item.question().sentence()).isEqualTo("가짜 문장 " + item.question().id());
            assertThat(item.excluded()).isFalse();
        });
        assertThat(opened).extracting(TodaySet::day, TodaySet::level, TodaySet::requestedCount, TodaySet::pickedBy, TodaySet::typeReasons)
                .containsExactly(DAY, 4, 20, "RULE", reasons);
        assertThat(studySets.findToday(account, DAY)).contains(opened);

        assertThat(jdbc.queryForList("""
                SELECT CONCAT_WS(',', question_id, item_order, pick_reason, type_id_at, difficulty_at, IFNULL(concept_id_at, '-'))
                FROM study_item WHERE study_set_id = ? ORDER BY item_order""", String.class, opened.setId()))
                .containsExactly(q3 + ",1,LOW_ACCURACY," + type + ",1,-", q1 + ",2,LESS_SOLVED," + type + ",4,12",
                        q2 + ",3,LEARNER_CHOICE," + type + ",5,-");
        assertThat(jdbc.queryForObject("SELECT CONCAT_WS(',', seq, rule_version) FROM study_set WHERE id = ?", String.class, opened.setId()))
                .isEqualTo("0,rule-7");
    }

    @Test
    @DisplayName("[5-4] 같은 날 두 번 열어도 세트는 하나이고, 두 번째에 넘긴 문제와 목표는 쓰지 않는다")
    void 두_번_열어도_하나다() {
        TodaySet first = open(account, DAY, 700, q1, q2);
        assertThat(open(account, DAY, 800, q3)).isEqualTo(first);
        assertThat(rows.count("study_set", "account_id = ?", account)).isEqualTo(1);
        assertThat(studySets.getLevel(account, DAY, 5)).contains(3);
    }

    @Test
    @DisplayName("[D-009] 다음 날은 다른 세트이고, 다른 학습자의 세트는 나오지 않는다")
    void 날짜와_사람마다_다르다() {
        TodaySet today = open(account, DAY, null, q1);
        assertThat(studySets.findToday(account, DAY.plusDays(1))).isEmpty();
        assertThat(studySets.findToday(rows.account(), DAY)).isEmpty();
        assertThat(open(account, DAY.plusDays(1), null, q1).setId()).isNotEqualTo(today.setId());
    }

    @Test
    @DisplayName("[I03] 자유 학습 세트만 있으면 오늘 세트가 없는 것이다")
    void 자유_학습은_오늘_세트가_아니다() {
        rows.studySet(account, 1);
        assertThat(studySets.findToday(account, DAY)).isEmpty();
    }

    @Test
    @DisplayName("[5-9] 처음 수준은 그 파트의 첫 세트에서 한 번만 저장한다. 이미 있는 수준은 목표가 달라도 그대로다")
    void 처음_수준은_한_번만() {
        assertThat(studySets.getLevel(account, DAY, 5)).isEmpty();
        assertThat(studySets.initialLevel(650)).isEqualTo(2);
        Instant before = clock.instant();
        assertThat(open(account, DAY, 650, q1).level()).isEqualTo(2);
        Instant leveledAt = leveledAt();
        // DB는 마이크로초에서 반올림한다
        assertThat(leveledAt).isBetween(before.minusMillis(1), clock.instant().plusMillis(1));
        assertThat(open(account, DAY.plusDays(1), 900, q2).level()).isEqualTo(2);
        assertThat(leveledAt()).isEqualTo(leveledAt);
        assertThat(studySets.getLevel(account, DAY, 5)).contains(2);
        assertThat(studySets.getLevel(account, DAY, 6)).isEmpty();
    }

    @Test
    @DisplayName("[D03] 새 문제가 0개여도 세트를 저장하고, 다시 열어도 0문제다")
    void 문제가_없어도_저장한다() {
        TodaySet empty = open(account, DAY, null);
        assertThat(empty.items()).isEmpty();
        assertThat(empty.requestedCount()).isEqualTo(20);
        assertThat(open(account, DAY, null, q1)).isEqualTo(empty);
    }

    @Test
    @DisplayName("[D03] 저장하다 실패하면 세트, 문제, 처음 수준이 모두 남지 않는다")
    void 실패하면_남지_않는다() {
        assertThatThrownBy(() -> open(account, DAY, 800, q1, q2, q1)).isInstanceOf(DataIntegrityViolationException.class);
        assertNothingSaved();
    }

    @Test
    @DisplayName("[I04] 추천 이유의 수가 문제 수와 다르면 저장하지 않는다")
    void 추천_이유의_수가_다름() {
        assertThatThrownBy(() -> transaction.execute(s -> studySets.openToday(account, DAY, 5, null, 20, picks(q1),
                List.of(new Allocation(type, 2, Reason.LESS_SOLVED, 0, 0)), "rule-1"))).isInstanceOf(IllegalArgumentException.class);
        assertNothingSaved();
    }

    @Test
    @DisplayName("[D-102] 오늘의 학습은 Part 5만 저장한다")
    void 다른_파트는_저장하지_않는다() {
        assertThatThrownBy(() -> transaction.execute(s -> studySets.openToday(account, DAY, 6, null, 20, List.of(), List.of(), "rule-1")))
                .isInstanceOf(IllegalArgumentException.class);
        assertNothingSaved();
    }

    @Test
    @DisplayName("[D03] 이미 저장된 추천 이유의 JSON을 읽는다. 이유를 남기지 않은 세트면 빈 목록이다")
    void 저장된_추천_이유를_읽는다() {
        long set = open(account, DAY, null).setId();
        jdbc.update("UPDATE study_set SET pick_reason = ? WHERE id = ?",
                "[{\"typeId\": 3, \"count\": 5, \"reason\": \"LOW_ACCURACY\", \"solved\": 10, \"correct\": 4}]", set);
        assertThat(studySets.findToday(account, DAY).orElseThrow().typeReasons())
                .containsExactly(new Allocation(3, 5, Reason.LOW_ACCURACY, 10, 4));
        jdbc.update("UPDATE study_set SET pick_reason = NULL WHERE id = ?", set);
        assertThat(studySets.findToday(account, DAY).orElseThrow().typeReasons()).isEmpty();
    }

    @Test
    @DisplayName("[I04] 부르는 쪽의 트랜잭션이 없으면 저장하지 않는다")
    void 트랜잭션이_없으면_멈춘다() {
        assertThatThrownBy(() -> studySets.openToday(account, DAY, 5, null, 20, List.of(), List.of(), "rule-1"))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertNothingSaved();
    }

    @Test
    @DisplayName("[D-042] 안 푼 문제가 숨겨지면 빠지고, 푼 뒤에 숨겨지면 채점 제외로 남는다. 다시 공개하면 돌아온다")
    void 숨긴_문제() {
        TodaySet today = open(account, DAY, null, q1, q2, q3);
        rows.answer(account, q1, today.items().getFirst().itemId());
        hide(q1);
        hide(q2);

        TodaySet hidden = studySets.findToday(account, DAY).orElseThrow();
        assertThat(hidden.items()).extracting(item -> item.question().id(), TodaySet.Item::excluded)
                .containsExactly(tuple(q1, true), tuple(q3, false));
        assertThat(hidden.typeReasons()).isEqualTo(today.typeReasons());

        jdbc.update("UPDATE question SET status = 'PUBLISHED' WHERE id IN (?, ?)", q1, q2);
        assertThat(studySets.findToday(account, DAY)).contains(today);
    }

    @Test
    @DisplayName("[D03] 뺄 문제: 지난날에 푼 문제, 그날 모든 세트의 문제, 끝난 복습의 문제, 남은 복습에서 이어진 새 문제")
    void 뺄_문제() {
        TodaySet yesterday = open(account, DAY.minusDays(1), null, q1, q2);
        rows.answer(account, q1, yesterday.items().getFirst().itemId());   // q2는 풀지 않고 남겨 다시 나올 수 있다
        open(account, DAY, null, q3);
        long free = rows.question(type, null);
        rows.studyItem(rows.studySet(account, 1), free, type);

        long finished = rows.question(type, null);
        long afterFinished = replace(finished);
        rows.review(account, finished);
        jdbc.update("UPDATE review SET next_review_on = NULL WHERE account_id = ? AND question_id = ?", account, finished);
        long left = rows.question(type, null);
        rows.review(account, left);
        long replaced = replace(left);
        long replacedAgain = replace(replaced);

        long other = rows.account();
        rows.review(other, rows.question(type, null));
        open(other, DAY, null, q2);

        assertThat(studySets.findUsedQuestionIds(account, DAY))
                .containsExactlyInAnyOrder(q1, q3, free, finished, left, replaced, replacedAgain)
                .doesNotContain(q2, afterFinished);
        assertThat(studySets.findUsedQuestionIds(rows.account(), DAY)).isEmpty();
    }

    @Test
    @DisplayName("[D03] 이어진 새 문제가 이미 그날 세트에 있어도 그다음에 이어진 문제까지 뺀다")
    void 이어진_문제가_세트에_있음() {
        rows.review(account, q1);
        long replaced = replace(q1);
        open(account, DAY, null, replaced);
        long replacedAgain = replace(replaced);
        assertThat(studySets.findUsedQuestionIds(account, DAY)).containsExactlyInAnyOrder(q1, replaced, replacedAgain);
    }

    @Test
    @Timeout(20)
    @DisplayName("[I03] 문제가 잘못 이어져 서로를 가리켜도 멈추지 않고 끝난다")
    void 서로_이어진_문제() {
        rows.review(account, q1);
        jdbc.update("UPDATE question SET replaced_by_id = ? WHERE id = ?", q2, q1);
        jdbc.update("UPDATE question SET replaced_by_id = ? WHERE id = ?", q1, q2);
        assertThat(studySets.findUsedQuestionIds(account, DAY)).containsExactlyInAnyOrder(q1, q2);
    }

    private Instant leveledAt() {
        return jdbc.queryForObject("SELECT leveled_at FROM learner_level WHERE account_id = ?", LocalDateTime.class, account)
                .toInstant(ZoneOffset.UTC);
    }

    private TodaySet open(long accountId, LocalDate day, Integer targetScore, long... questionIds) {
        List<Allocation> reasons = questionIds.length == 0 ? List.of()
                : List.of(new Allocation(type, questionIds.length, Reason.LESS_SOLVED, 0, 0));
        return transaction.execute(s -> studySets.openToday(accountId, day, 5, targetScore, 20, picks(questionIds), reasons, "rule-1"));
    }

    private List<QuestionPick> picks(long... questionIds) {
        return LongStream.of(questionIds).mapToObj(id -> new QuestionPick(id, type, 3, null, Reason.LESS_SOLVED)).toList();
    }

    private void hide(long question) {
        jdbc.update("UPDATE question SET status = 'HIDDEN' WHERE id = ?", question);
    }

    private long replace(long question) {
        long fixed = rows.question(type, null);
        jdbc.update("UPDATE question SET status = 'HIDDEN', replaced_by_id = ? WHERE id = ?", fixed, question);
        return fixed;
    }

    private void assertNothingSaved() {
        assertThat(rows.count("study_set", "account_id = ?", account)).isZero();
        assertThat(rows.count("study_item", "question_id IN (?, ?)", q1, q2)).isZero();
        assertThat(rows.count("learner_level", "account_id = ?", account)).isZero();
    }

    private static List<Long> questionIds(TodaySet set) {
        return set.items().stream().map(item -> item.question().id()).toList();
    }
}
