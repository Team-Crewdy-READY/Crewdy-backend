package com.ready.toeic;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;

/** DB 테스트에 쓰는 가짜 줄. 서비스 코드가 아직 없어 SQL로 바로 넣는다. */
class TestRows {

    static final LocalDate DAY = LocalDate.of(2027, 1, 13);
    static final LocalDateTime AT = LocalDateTime.of(2027, 1, 13, 0, 0);

    private final JdbcTemplate jdbc;

    TestRows(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 칸 이름과 값을 번갈아 받아 한 줄을 넣고 id를 돌려준다. 적지 않은 칸은 NULL이다. */
    long insert(String table, Object... columns) {
        Map<String, Object> row = new HashMap<>();
        for (int i = 0; i < columns.length; i += 2) {
            row.put((String) columns[i], columns[i + 1]);
        }
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .executeAndReturnKey(row).longValue();
    }

    long account() {
        return insert("account", "email", unique() + "@example.com", "name", "김토익", "role", "LEARNER",
                "created_at", AT);
    }

    long account(String email, String passwordHash, String role) {
        return insert("account", "email", email, "password_hash", passwordHash, "name", "김토익", "role", role, "created_at", AT);
    }

    long type() {
        return type(5);
    }

    long type(int part) {
        return insert("question_type", "part", part, "name", unique(), "sort_order", 1);
    }

    long group() {
        return insert("question_group", "group_no", unique(), "part", 6);
    }

    /** 묶음이 있으면 묶음과 같은 Part 6이다. 유형도 같은 파트의 것을 넘긴다. */
    long question(long typeId, Long groupId) {
        return insert("question", "question_no", unique(), "part", groupId == null ? 5 : 6, "group_id", groupId, "type_id", typeId,
                "concept_id", 7, "body", "가짜 문장", "answer", "A", "explanation", "가짜 해설", "difficulty", 3,
                "source", "PARTNER", "provider", "가짜", "permission_status", "ALLOWED", "status", "PUBLISHED",
                "version", 0);
    }

    long word() {
        return insert("word", "word", unique(), "difficulty", 2, "provider", "가짜", "permission_status", "ALLOWED",
                "status", "PUBLISHED");
    }

    long studySet(long accountId) {
        return studySet(accountId, 0);
    }

    long studySet(long accountId, int seq) {
        return insert("study_set", "account_id", accountId, "study_date", DAY, "seq", seq, "requested_count", 10,
                "picked_by", "RULE", "rule_version", "rule-1");
    }

    long studyItem(long setId, long questionId, long typeId) {
        return insert("study_item", "study_set_id", setId, "question_id", questionId, "item_order", 1,
                "pick_reason", "LOW_ACCURACY", "type_id_at", typeId, "difficulty_at", 3, "concept_id_at", 7);
    }

    long answer(long accountId, long questionId, long itemId) {
        return insert("answer", "account_id", accountId, "question_id", questionId, "study_item_id", itemId,
                "choice", "B", "is_correct", false, "elapsed_ms", 21500, "cause", "TRAP", "level_at", 3,
                "first_choice", "A", "change_count", 1, "first_choice_ms", 8000,
                "choice_trap_at", "FAKE_TRAP", "taxonomy_version", "fake-1", "answered_at", AT);
    }

    long review(long accountId, long questionId) {
        return insert("review", "account_id", accountId, "question_id", questionId, "stage", 1, "round", 1,
                "next_review_on", DAY.plusDays(1));
    }

    long reviewAnswer(long reviewId, long questionId) {
        return insert("review_answer", "review_id", reviewId, "question_id", questionId, "stage", 1, "round", 1,
                "choice", "A", "is_correct", true, "answered_at", AT);
    }

    long earlyPractice(long reviewId, long questionId, String attemptId) {
        return insert("early_practice", "review_id", reviewId, "question_id", questionId, "attempt_id", attemptId,
                "choice", "A", "is_correct", true, "answered_at", AT);
    }

    long groupDraft(long setId, long groupId) {
        return insert("group_draft", "study_set_id", setId, "group_id", groupId, "choices_json", "{}",
                "elapsed_ms", 1000, "updated_at", AT);
    }

    long wordItem(long accountId, long wordId) {
        long setId = insert("word_set", "account_id", accountId, "study_date", DAY);
        return insert("word_item", "word_set_id", setId, "word_id", wordId, "question_kind", "MEANING",
                "switched_to_meaning", false, "choices", "{}", "answer", "A");
    }

    long wordReview(long accountId, long wordId) {
        return insert("word_review", "account_id", accountId, "word_id", wordId, "stage", 1,
                "next_review_on", DAY.plusDays(1));
    }

    static String unique() {
        return UUID.randomUUID().toString();
    }

    int count(String table, String where, Object... args) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + where, Integer.class, args);
    }

    List<String> strings(String sql) {
        return jdbc.queryForList(sql, String.class);
    }
}
