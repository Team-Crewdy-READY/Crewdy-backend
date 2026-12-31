package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 같은 일이 동시에 두 번 와도 한 번만 남는지 표의 제약으로 본다 (개발규칙 1-6). 409 응답은 기능을 만들 때 본다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class DuplicateRaceTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactionManager;

    TestRows rows;
    long account;
    long type;
    long question;

    @BeforeEach
    void setUp() {
        rows = new TestRows(jdbc);
        account = rows.account();
        type = rows.type();
        question = rows.question(type, null);
    }

    @Test
    @DisplayName("[docs#166] 같은 날 오늘 세트를 동시에 2번 만들어도 1건이다")
    void 오늘_세트() throws Exception {
        assertOnlyOneSaved(() -> rows.studySet(account));
        assertThat(rows.count("study_set", "account_id = ?", account)).isEqualTo(1);
    }

    @Test
    @DisplayName("[D-009] 같은 답을 동시에 2번 저장해도 첫 풀이와 복습이 1건씩이다")
    void 첫_풀이와_복습() throws Exception {
        long item = rows.studyItem(rows.studySet(account), question, type);
        assertOnlyOneSaved(() -> {
            rows.answer(account, question, item);
            return rows.review(account, question);
        });
        assertThat(rows.count("answer", "account_id = ?", account)).isEqualTo(1);
        assertThat(rows.count("review", "account_id = ?", account)).isEqualTo(1);
    }

    @Test
    @DisplayName("[D-009] 다른 세트에서 같은 문제를 동시에 풀어도 첫 풀이는 1건이다")
    void 다른_세트의_같은_문제() throws Exception {
        Queue<Long> items = new ConcurrentLinkedQueue<>(List.of(
                rows.studyItem(rows.studySet(account, 0), question, type),
                rows.studyItem(rows.studySet(account, 1), question, type)));
        assertOnlyOneSaved(() -> rows.answer(account, question, items.remove()));
    }

    @Test
    @DisplayName("[docs#166] 같은 문제의 복습을 동시에 2번 등록해도 1건이다")
    void 복습_등록() throws Exception {
        assertOnlyOneSaved(() -> rows.review(account, question));
    }

    @Test
    @DisplayName("[docs#166] 같은 회차의 복습과 같은 attemptId의 미리 풀기는 1건이다")
    void 복습과_미리_풀기() throws Exception {
        long review = rows.review(account, question);
        String attempt = TestRows.unique();
        assertOnlyOneSaved(() -> rows.reviewAnswer(review, question));
        assertOnlyOneSaved(() -> rows.earlyPractice(review, question, attempt));
        assertThat(rows.count("review_answer", "review_id = ?", review)).isEqualTo(1);
        assertThat(rows.count("early_practice", "review_id = ?", review)).isEqualTo(1);
    }

    @Test
    @DisplayName("[D-102] 고르던 답을 동시에 2번 저장해도 1건이다")
    void 고르던_답() throws Exception {
        long set = rows.studySet(account);
        long group = rows.group();
        assertOnlyOneSaved(() -> rows.groupDraft(set, group));
        assertThat(rows.count("group_draft", "study_set_id = ?", set)).isEqualTo(1);
    }

    @Test
    @DisplayName("[D-102] 같은 묶음을 동시에 2번 채점해도 문제마다 첫 풀이가 1건이고 고르던 답이 없다")
    void 묶음_채점() throws Exception {
        long group = rows.group();
        long part6 = rows.type(6);
        long first = rows.question(part6, group);
        long second = rows.question(part6, group);
        long set = rows.studySet(account);
        long firstItem = rows.studyItem(set, first, part6);
        long secondItem = rows.studyItem(set, second, part6);
        rows.groupDraft(set, group);

        assertOnlyOneSaved(() -> {
            rows.answer(account, first, firstItem);
            rows.answer(account, second, secondItem);
            return jdbc.update("DELETE FROM group_draft WHERE study_set_id = ? AND group_id = ?", set, group);
        });
        assertThat(rows.count("answer", "account_id = ?", account)).isEqualTo(2);
        assertThat(rows.count("group_draft", "study_set_id = ?", set)).isZero();
    }

    @Test
    @DisplayName("[D03] 어휘 답이 동시에 2번 오면 하나만 채우고 먼저 온 답이 남는다")
    void 어휘_답() throws Exception {
        long item = rows.wordItem(account, rows.word());
        List<Integer> changed = new ArrayList<>();
        for (Future<Integer> result : race(() -> jdbc.update(
                "UPDATE word_item SET choice = 'A', is_correct = TRUE, answered_at = ? WHERE id = ? AND choice IS NULL",
                TestRows.AT, item))) {
            changed.add(result.get());
        }
        assertThat(changed).containsExactlyInAnyOrder(1, 0);
    }

    @Test
    @DisplayName("[D-094] 메일을 동시에 2번 청해도 줄은 하나이고 수는 2다")
    void 메일_수() throws Exception {
        String ip = TestRows.unique();
        for (Future<Integer> result : race(() -> jdbc.update("""
                INSERT INTO email_send_count (count_date, kind, ip, sent_count) VALUES (?, 'IP', ?, 1)
                ON DUPLICATE KEY UPDATE sent_count = sent_count + 1""", TestRows.DAY, ip))) {
            result.get();
        }
        assertThat(jdbc.queryForList("SELECT sent_count FROM email_send_count WHERE ip = ?", Integer.class, ip))
                .containsExactly(2);
    }

    private <T extends Number> void assertOnlyOneSaved(Callable<T> work) throws Exception {
        int saved = 0;
        for (Future<T> result : race(work)) {
            try {
                result.get();
                saved++;
            } catch (ExecutionException e) {
                assertThat(e.getCause()).isInstanceOf(DuplicateKeyException.class);
            }
        }
        assertThat(saved).isEqualTo(1);
    }

    /** 두 연결이 저마다 트랜잭션을 연 뒤 함께 시작한다. */
    private <T> List<Future<T>> race(Callable<T> work) throws InterruptedException {
        CyclicBarrier start = new CyclicBarrier(2);
        Callable<T> inTransaction = () -> new TransactionTemplate(transactionManager).execute(status -> {
            try {
                jdbc.queryForObject("SELECT 1", Integer.class);
                start.await(10, TimeUnit.SECONDS);
                return work.call();
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            return pool.invokeAll(List.of(inTransaction, inTransaction));
        }
    }
}
