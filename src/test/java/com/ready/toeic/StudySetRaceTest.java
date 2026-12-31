package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;

import com.ready.toeic.learning.practice.application.usecase.Allocation;
import com.ready.toeic.learning.practice.application.usecase.QuestionPick;
import com.ready.toeic.learning.practice.application.usecase.QuestionPick.Reason;
import com.ready.toeic.learning.practice.application.usecase.StudySetUseCase;
import com.ready.toeic.learning.practice.application.usecase.TodaySet;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@Import({TestcontainersConfiguration.class, FakeQuestions.class})
@SpringBootTest
class StudySetRaceTest {

    @Autowired
    StudySetUseCase studySets;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transaction;

    TestRows rows;
    long account;
    long type;

    @BeforeEach
    void setUp() {
        rows = new TestRows(jdbc);
        account = rows.account();
        type = rows.type();
    }

    @RepeatedTest(5)
    @DisplayName("[D-009] 계정을 잠그고 동시에 열면 둘 다 같은 세트를 받는다")
    void 잠그고_동시에_연다() throws Exception {
        List<TodaySet> opened = openTwice(true);
        assertThat(opened).hasSize(2);
        assertThat(opened.getFirst()).isEqualTo(opened.getLast());
        assertOneSet();
    }

    @RepeatedTest(5)
    @DisplayName("[개발규칙 1-6] 계정을 잠그지 않고 동시에 열어도 세트는 하나다")
    void 잠그지_않아도_하나다() throws Exception {
        assertThat(openTwice(false)).isNotEmpty();
        assertOneSet();
    }

    @RepeatedTest(5)
    @DisplayName("[개발규칙 1-6] 수준이 이미 있을 때도 세트의 UNIQUE가 막아 하나다")
    void 수준이_있어도_하나다() throws Exception {
        rows.insert("learner_level", "account_id", account, "part", 5, "level", 3, "leveled_at", TestRows.AT);
        assertThat(openTwice(false)).isNotEmpty();
        assertOneSet();
    }

    /** 서로 다른 문제로 연다. 실패한 쪽은 뺀다 */
    private List<TodaySet> openTwice(boolean lock) throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        List<Callable<TodaySet>> both = List.of(open(start, lock, rows.question(type, null)), open(start, lock, rows.question(type, null)));
        List<TodaySet> opened = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (Future<TodaySet> result : pool.invokeAll(both)) {
                try {
                    opened.add(result.get());
                } catch (ExecutionException e) {
                    assertThat(e.getCause()).isInstanceOf(DataAccessException.class);
                }
            }
        }
        return opened;
    }

    private Callable<TodaySet> open(CyclicBarrier start, boolean lock, long question) {
        return () -> transaction.execute(s -> {
            await(start);
            if (lock) {
                jdbc.queryForObject("SELECT id FROM account WHERE id = ? FOR UPDATE", Long.class, account);
            }
            return studySets.openToday(account, TestRows.DAY, 5, null, 20,
                    List.of(new QuestionPick(question, type, 3, null, Reason.LESS_SOLVED)),
                    List.of(new Allocation(type, 1, Reason.LESS_SOLVED, 0, 0)), "rule-1");
        });
    }

    private static void await(CyclicBarrier start) {
        try {
            start.await(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void assertOneSet() {
        assertThat(rows.count("study_set", "account_id = ?", account)).isEqualTo(1);
        assertThat(rows.count("study_item", "study_set_id IN (SELECT id FROM study_set WHERE account_id = ?)", account)).isEqualTo(1);
        assertThat(rows.count("learner_level", "account_id = ?", account)).isEqualTo(1);
    }
}
