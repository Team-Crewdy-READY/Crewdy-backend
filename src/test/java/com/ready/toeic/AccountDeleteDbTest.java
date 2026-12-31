package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** 탈퇴할 때 지우는 순서로 그 사람의 기록만 모두 지울 수 있는지 본다 (D-082). */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class AccountDeleteDbTest {

    private static final String SETS = "study_set_id IN (SELECT id FROM study_set WHERE account_id = ?)";
    private static final String REVIEWS = "review_id IN (SELECT id FROM review WHERE account_id = ?)";

    /** 지우는 순서. 가리키는 쪽이 먼저다 */
    private static final Map<String, String> OWNED = new LinkedHashMap<>();

    static {
        OWNED.put("answer_cause", "answer_id IN (SELECT id FROM answer WHERE account_id = ?)");
        OWNED.put("answer", "account_id = ?");
        OWNED.put("group_draft", SETS);
        OWNED.put("today_review", "account_id = ?");
        OWNED.put("review_answer", REVIEWS);
        OWNED.put("early_practice", REVIEWS);
        OWNED.put("review", "account_id = ?");
        OWNED.put("study_item", SETS);
        OWNED.put("study_set", "account_id = ?");
        OWNED.put("learner_level", "account_id = ?");
        OWNED.put("word_item", "word_set_id IN (SELECT id FROM word_set WHERE account_id = ?)");
        OWNED.put("word_set", "account_id = ?");
        OWNED.put("word_review", "account_id = ?");
        OWNED.put("study_plan", "account_id = ?");
        OWNED.put("weekly_result", "account_id = ?");
        OWNED.put("ai_report", "account_id = ?");
        OWNED.put("ai_consent_log", "account_id = ?");
        OWNED.put("social_account", "account_id = ?");
        OWNED.put("learning_goal", "account_id = ?");
        // 아래 둘은 account에 외래키가 없어 빠뜨려도 DB가 막지 못한다
        OWNED.put("SPRING_SESSION", "PRINCIPAL_NAME = CAST(? AS CHAR)");
        OWNED.put("email_code", "email = (SELECT email FROM account WHERE id = ?)");
        OWNED.put("account", "id = ?");
    }

    @Autowired
    JdbcTemplate jdbc;

    TestRows rows;

    @BeforeEach
    void setUp() {
        rows = new TestRows(jdbc);
    }

    @Test
    @DisplayName("[D-082] 탈퇴하면 그 사람의 기록만 모두 지워지고, 문제 오류는 알린 계정만 비운다")
    void 그_사람의_기록만_지운다() {
        long leaving = learner();
        long staying = learner();
        List<String> withAccountId = rows.strings("""
                SELECT TABLE_NAME FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND COLUMN_NAME = 'account_id'""");
        assertThat(OWNED.keySet()).containsAll(withAccountId);
        OWNED.forEach((table, where) -> assertThat(rows.count(table, where, leaving)).as(table).isPositive());
        assertThat(rows.count("ai_consent_log", "account_id = ?", leaving)).isEqualTo(2);
        assertThat(sessionAttributes(leaving)).isEqualTo(1);
        List<Long> reports = jdbc.queryForList("SELECT id FROM question_report WHERE reporter_account_id = ?",
                Long.class, leaving);

        jdbc.update("UPDATE question_report SET reporter_account_id = NULL WHERE reporter_account_id = ?", leaving);
        String leavingEmail = email(leaving);
        List<String> notDeleted = new ArrayList<>();
        OWNED.forEach((table, where) -> {
            if (jdbc.update("DELETE FROM " + table + " WHERE " + where, leaving) == 0) {
                notDeleted.add(table);
            }
        });

        assertThat(notDeleted).isEmpty();
        OWNED.forEach((table, where) -> {
            assertThat(rows.count(table, where, leaving)).as(table).isZero();
            assertThat(rows.count(table, where, staying)).as(table).isPositive();
        });
        // 계정을 지운 뒤에는 위의 조건으로 찾을 수 없어 이메일로 다시 본다
        assertThat(rows.count("email_code", "email = ?", leavingEmail)).isZero();
        assertThat(sessionAttributes(leaving)).isZero();
        assertThat(sessionAttributes(staying)).isEqualTo(1);
        assertThat(reports).hasSize(1);
        assertThat(rows.count("question_report", "id = ? AND reporter_account_id IS NULL", reports.getFirst()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("[D-109] 지운 계정의 번호를 새 계정이 쓰지 않는다")
    void 번호를_다시_쓰지_않는다() {
        long last = rows.account();
        jdbc.update("DELETE FROM account WHERE id = ?", last);
        assertThat(rows.account()).isGreaterThan(last);
    }

    private String email(long account) {
        return jdbc.queryForObject("SELECT email FROM account WHERE id = ?", String.class, account);
    }

    /** 세션에 딸린 값. ATTRIBUTE_NAME에 계정 번호를 넣어 세션이 지워진 뒤에도 찾는다 */
    private int sessionAttributes(long account) {
        return rows.count("SPRING_SESSION_ATTRIBUTES", "ATTRIBUTE_NAME = ?", "fake-" + account);
    }

    private void session(long account) {
        String id = TestRows.unique();
        jdbc.update("""
                INSERT INTO SPRING_SESSION (PRIMARY_ID, SESSION_ID, CREATION_TIME, LAST_ACCESS_TIME,
                       MAX_INACTIVE_INTERVAL, EXPIRY_TIME, PRINCIPAL_NAME) VALUES (?, ?, 0, 0, 1800, 4102444800000, ?)""",
                id, TestRows.unique(), String.valueOf(account));
        jdbc.update("INSERT INTO SPRING_SESSION_ATTRIBUTES VALUES (?, ?, ?)", id, "fake-" + account, new byte[] {1});
    }

    private long learner() {
        long account = rows.account();
        long type = rows.type(6);
        long group = rows.group();
        long question = rows.question(type, group);
        long word = rows.word();
        long set = rows.studySet(account);
        long answer = rows.answer(account, question, rows.studyItem(set, question, type));
        jdbc.update("INSERT INTO answer_cause VALUES (?, 'VOCA', ?)", answer, TestRows.AT);
        rows.groupDraft(set, group);
        long review = rows.review(account, question);
        rows.insert("today_review", "account_id", account, "study_date", TestRows.DAY, "review_id", review,
                "question_id", question, "pick_order", 1);
        rows.reviewAnswer(review, question);
        rows.earlyPractice(review, question, TestRows.unique());
        rows.insert("learner_level", "account_id", account, "part", 5, "level", 3, "leveled_at", TestRows.AT);
        rows.wordItem(account, word);
        rows.wordReview(account, word);
        rows.insert("study_plan", "account_id", account, "week_start", TestRows.DAY, "plan_no", 1, "daily_count", 10,
                "is_custom", false, "focus_types", "[]", "created_at", TestRows.AT);
        rows.insert("weekly_result", "account_id", account, "week_start", TestRows.DAY, "credited_count", 50,
                "weekly_target", 100, "confirmed_at", TestRows.AT);
        rows.insert("ai_report", "account_id", account, "kind", "ANALYSIS", "target_id", set,
                "report_date", TestRows.DAY, "status", "PENDING", "fixed_text_json", "{}", "created_at", TestRows.AT);
        rows.insert("ai_consent_log", "account_id", account, "agreed", true, "consent_version", "fake-v1",
                "changed_at", TestRows.AT);
        rows.insert("ai_consent_log", "account_id", account, "agreed", false, "changed_at", TestRows.AT);
        rows.insert("social_account", "account_id", account, "provider", "KAKAO",
                "provider_user_id", TestRows.unique(), "linked_at", TestRows.AT);
        rows.insert("learning_goal", "account_id", account, "target_score", 800, "updated_at", TestRows.AT);
        rows.insert("question_report", "question_id", question, "reporter_account_id", account,
                "reason", "OTHER", "reported_at", TestRows.AT);
        session(account);
        rows.insert("email_code", "email", email(account), "purpose", "PASSWORD_RESET", "code_hash", "fake-hash",
                "expires_at", TestRows.AT, "fail_count", 0);
        return account;
    }
}
