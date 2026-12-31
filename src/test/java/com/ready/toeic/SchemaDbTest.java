package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

/** 첫 마이그레이션이 만든 표가 DB설계와 같은지 본다 (docs#166). */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class SchemaDbTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    Flyway flyway;

    TestRows rows;

    @BeforeEach
    void setUp() {
        rows = new TestRows(jdbc);
    }

    @Test
    @DisplayName("[docs#166] 빈 DB에 표 42개를 만들고, 다시 실행하면 아무것도 하지 않는다")
    void 설치하고_다시_실행한다() {
        assertThat(rows.strings("""
                SELECT TABLE_NAME FROM information_schema.TABLES
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME <> 'flyway_schema_history'""")).hasSize(42);
        assertThat(flyway.migrate().migrationsExecuted).isZero();
        flyway.validate();
    }

    @Test
    @DisplayName("[D-082, D-109] 권한·조회 기록의 대상 계정과 관리자가 한 일의 칸에는 외래키가 없다")
    void 남길_번호에는_외래키가_없다() {
        assertThat(rows.strings("""
                SELECT CONCAT(TABLE_NAME, '.', COLUMN_NAME) FROM information_schema.KEY_COLUMN_USAGE
                WHERE TABLE_SCHEMA = DATABASE() AND REFERENCED_TABLE_NAME = 'account'
                  AND COLUMN_NAME <> 'account_id'""")).containsExactly("question_report.reporter_account_id");
    }

    @Test
    @DisplayName("[docs#166] 탈퇴할 때 저절로 지우는 외래키는 세션 표에만 있다")
    void 저절로_지우지_않는다() {
        assertThat(rows.strings("""
                SELECT TABLE_NAME FROM information_schema.REFERENTIAL_CONSTRAINTS
                WHERE CONSTRAINT_SCHEMA = DATABASE() AND DELETE_RULE <> 'NO ACTION'"""))
                .containsExactly("SPRING_SESSION_ATTRIBUTES");
    }

    @Test
    @DisplayName("[docs#166] 최근 풀이, 복습할 것, 최근 분석을 찾는 인덱스가 있다")
    void 인덱스가_있다() {
        assertThat(rows.strings("""
                SELECT CONCAT(TABLE_NAME, '(', GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX), ')')
                FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE() AND INDEX_NAME LIKE 'ix\\_%' GROUP BY TABLE_NAME, INDEX_NAME"""))
                .containsExactlyInAnyOrder("answer(account_id,answered_at)", "review(account_id,next_review_on)",
                        "word_review(account_id,next_review_on)", "ai_report(account_id,kind,report_date)");
    }

    @Test
    @DisplayName("[docs#166] 두 번 저장을 막는 UNIQUE가 DB설계 2-3과 같다")
    void 중복을_막는_키가_있다() {
        assertThat(rows.strings("""
                SELECT CONCAT(TABLE_NAME, '(', GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX), ')')
                FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE() AND NON_UNIQUE = 0 AND INDEX_NAME LIKE 'uk\\_%'
                GROUP BY TABLE_NAME, INDEX_NAME""")).containsExactlyInAnyOrder(
                "account(email)",
                "social_account(provider,provider_user_id)", "social_account(account_id,provider)",
                "email_code(email,purpose)",
                "email_send_count(count_date,kind,ip)",
                "learning_goal(account_id)",
                "type_group(code)",
                "question_type(part,name)",
                "import_file(kind,content_hash)",
                "question(question_no)", "question(replaced_by_id)",
                "question_group(group_no)",
                "passage(group_id,seq)",
                "media(group_id,seq)",
                "question_choice(question_id,label)",
                "word(word)",
                "word_meaning(word_id,seq)",
                "lesson(part,type_id,title)",
                "question_report(reporter_account_id,question_id)",
                "study_plan(account_id,week_start,plan_no)",
                "weekly_result(account_id,week_start)",
                "learner_level(account_id,part)",
                "study_set(account_id,study_date,seq)",
                "study_item(study_set_id,question_id)",
                "group_draft(study_set_id,group_id)",
                "answer(account_id,question_id)", "answer(study_item_id)",
                "review(account_id,question_id)",
                "today_review(account_id,study_date,review_id)",
                "review_answer(review_id,round)",
                "early_practice(review_id,attempt_id)",
                "word_set(account_id,study_date)",
                "word_item(word_set_id,word_id)",
                "word_review(account_id,word_id)",
                "pilot_weekly_metric(week_start,metric)",
                "ai_report(kind,target_id)");
    }

    @Test
    @DisplayName("[개발규칙 5장] 비밀번호와 인증번호는 해시 칸만 있다")
    void 원문_칸이_없다() {
        assertThat(rows.strings("""
                SELECT CONCAT(TABLE_NAME, '.', COLUMN_NAME) FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND (COLUMN_NAME LIKE '%password%'
                   OR (TABLE_NAME = 'email_code' AND COLUMN_NAME LIKE '%code%'))"""))
                .containsExactlyInAnyOrder("account.password_hash", "email_code.code_hash");
    }

    @Test
    @DisplayName("[D-097] 이메일은 대소문자가 달라도 같고, 악센트가 다르면 다르다")
    void 이메일을_비교한다() {
        String email = TestRows.unique() + "e@example.com";
        rows.insert("account", "email", email, "name", "가", "role", "LEARNER", "created_at", TestRows.AT);

        assertThatThrownBy(() -> rows.insert("account", "email", email.toUpperCase(), "name", "나", "role", "LEARNER",
                "created_at", TestRows.AT))
                .isInstanceOf(DuplicateKeyException.class);
        rows.insert("account", "email", email.replace("e@", "é@"), "name", "다", "role", "LEARNER",
                "created_at", TestRows.AT);
    }

    @Test
    @DisplayName("[D-093] 회사가 준 번호는 대소문자를 구분한다")
    void 회사가_준_번호를_비교한다() {
        String id = "a" + TestRows.unique();
        rows.insert("social_account", "account_id", rows.account(), "provider", "GOOGLE", "provider_user_id", id,
                "linked_at", TestRows.AT);
        rows.insert("social_account", "account_id", rows.account(), "provider", "GOOGLE", "provider_user_id",
                id.toUpperCase(), "linked_at", TestRows.AT);
        assertThat(rows.count("social_account", "provider_user_id = ?", id)).isEqualTo(1);
    }

    @Test
    @DisplayName("[docs#166] 대소문자만 다른 단어는 다른 단어다")
    void 단어를_비교한다() {
        String word = "polish" + TestRows.unique();
        for (String spelling : new String[] {word, word.toUpperCase()}) {
            rows.insert("word", "word", spelling, "provider", "가짜", "permission_status", "ALLOWED",
                    "status", "PUBLISHED");
        }
        assertThat(rows.count("word", "word = ?", word)).isEqualTo(1);
    }

    @Test
    @DisplayName("[D02] 콘텐츠 작업 기록은 문제, 단어, 개념 자료 가운데 하나에만 붙는다")
    void 작업_기록은_하나에만_붙는다() {
        long question = rows.question(rows.type(), null);
        long word = rows.word();
        // 고친 문제로 바꾼 기록에는 이유가 없다
        rows.insert("content_status_log", "question_id", question, "action", "REPLACE", "acted_at", TestRows.AT);

        assertThatThrownBy(() -> rows.insert("content_status_log", "question_id", question, "word_id", word,
                "action", "HIDE", "reason", "가짜", "acted_at", TestRows.AT))
                .hasMessageContaining("ck_content_status_log_one_target");
        assertThatThrownBy(() -> rows.insert("content_status_log", "action", "HIDE", "reason", "가짜",
                "acted_at", TestRows.AT)).hasMessageContaining("ck_content_status_log_one_target");
    }
}
