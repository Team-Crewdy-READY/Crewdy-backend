package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** 나중에 추천과 예측에 쓸 기록이 빠짐없이 남는지 본다 (docs#195의 B1, docs#166). */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class TrainingRowDbTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    @DisplayName("[docs#166] 풀이 하나에서 학습용 데이터 한 줄을 빈칸 없이 뽑는다")
    void 풀이에서_한_줄을_뽑는다() {
        TestRows rows = new TestRows(jdbc);
        long account = rows.account();
        long type = rows.type();
        long question = rows.question(type, null);
        long answer = rows.answer(account, question, rows.studyItem(rows.studySet(account), question, type));

        Map<String, Object> row = jdbc.queryForMap("""
                SELECT a.account_id, a.question_id, a.answered_at, a.choice, a.is_correct, a.level_at, a.elapsed_ms,
                       a.first_choice, a.change_count, a.first_choice_ms,
                       a.choice_trap_at, a.taxonomy_version,
                       i.item_order, i.pick_reason, i.type_id_at, i.difficulty_at, i.concept_id_at,
                       s.picked_by, s.rule_version
                FROM answer a JOIN study_item i ON i.id = a.study_item_id JOIN study_set s ON s.id = i.study_set_id
                WHERE a.id = ?""", answer);
        assertThat(row).hasSize(19).doesNotContainValue(null);
    }

    @Test
    @DisplayName("[docs#195] 답을 고르는 과정을 모르면 비워 두고 0과 구분한다")
    void 모르는_값은_비운다() {
        TestRows rows = new TestRows(jdbc);
        long account = rows.account();
        long type = rows.type();
        long question = rows.question(type, null);
        rows.insert("answer", "account_id", account, "question_id", question,
                "study_item_id", rows.studyItem(rows.studySet(account), question, type), "choice", "DONT_KNOW",
                "is_correct", false, "level_at", 3, "change_count", 0, "answered_at", TestRows.AT);

        assertThat(rows.count("answer", """
                account_id = ? AND change_count = 0 AND elapsed_ms IS NULL AND first_choice IS NULL
                AND first_choice_ms IS NULL""", account)).isEqualTo(1);
    }

    @Test
    @DisplayName("[docs#166] 어휘 답 하나에서도 낸 시각과 문제의 종류까지 뽑는다")
    void 어휘에서_한_줄을_뽑는다() {
        TestRows rows = new TestRows(jdbc);
        long account = rows.account();
        long item = rows.wordItem(account, rows.word());
        jdbc.update("""
                UPDATE word_item SET choice = 'A', is_correct = TRUE, elapsed_ms = 4200, answered_at = ?,
                       next_review_on = ? WHERE id = ?""", TestRows.AT, TestRows.DAY.plusDays(3), item);

        Map<String, Object> row = jdbc.queryForMap("""
                SELECT s.account_id, i.word_id, i.question_kind, i.switched_to_meaning, i.answer, i.choice, i.is_correct,
                       i.elapsed_ms, i.answered_at, i.next_review_on
                FROM word_item i JOIN word_set s ON s.id = i.word_set_id WHERE i.id = ?""", item);
        assertThat(row).hasSize(10).doesNotContainValue(null);
    }
}
