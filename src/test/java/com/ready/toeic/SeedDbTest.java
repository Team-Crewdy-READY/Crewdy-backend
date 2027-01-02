package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.ThrowingConsumer;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/** 가짜 데이터가 docs의 가상데이터 5·6장의 숫자와 같은지 본다 (docs#166). */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class SeedDbTest {

    static final Path SEED = Path.of("db/seed/seed.sql");
    static final String TODAY = "2027-01-13";
    static final String TABLES = """
            SELECT table_name FROM information_schema.tables
            WHERE table_schema = DATABASE() AND table_name <> 'flyway_schema_history'""";

    @Autowired
    DataSource dataSource;
    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void 넣은_것을_지운다() throws Exception {
        // 다른 테스트에 남지 않게 비운다. 유형과 묶음은 마이그레이션이 넣고 가짜 데이터도 같은 값을 넣으므로 남긴다 (docs#172)
        List<String> tables = strings(TABLES + " AND table_name NOT IN ('type_group', 'question_type')");
        withOwnConnection(connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.execute("SET FOREIGN_KEY_CHECKS = 0");
                for (String table : tables) {
                    statement.execute("DELETE FROM " + table);
                }
            }
        });
    }

    @Test
    @DisplayName("[docs#166] 두 번 넣어도 같은 결과이고 직접 넣은 기록은 지운다")
    void 다시_넣으면_처음으로_돌아간다() throws Exception {
        seed(TODAY);
        List<Integer> first = rowCounts();
        // 번호를 직접 정한 표는 내용까지 같다
        String checksum = "CHECKSUM TABLE account, question, study_set, study_item, answer, review";
        List<Map<String, Object>> contents = jdbc.queryForList(checksum);
        new TestRows(jdbc).account();
        jdbc.update("DELETE FROM answer_cause");
        jdbc.update("UPDATE answer SET elapsed_ms = 1");
        seed(TODAY);
        assertThat(rowCounts()).isEqualTo(first);
        assertThat(jdbc.queryForList(checksum)).isEqualTo(contents);
    }

    @Test
    @DisplayName("[docs#166] 표를 더하면 비우는 목록에도 더해야 한다")
    void 모든_표를_비운다() throws Exception {
        String sql = Files.readString(SEED);
        assertThat(jdbc.queryForList(TABLES, String.class)).allSatisfy(table -> assertThat(sql).contains("DELETE FROM " + table + ";"));
    }

    @Test
    @DisplayName("[docs#166] example.com이 아닌 계정이 있으면 아무것도 지우지 않는다")
    void 진짜_계정이_있으면_멈춘다() throws Exception {
        seed(TODAY);
        new TestRows(jdbc).insert("account", "email", "real@example.org", "name", "가짜", "role", "LEARNER", "created_at", TestRows.AT);
        List<Integer> before = rowCounts();
        assertThatThrownBy(() -> seed(TODAY)).hasStackTraceContaining("only_example_com_accounts");
        assertThat(rowCounts()).isEqualTo(before);
    }

    @Test
    @DisplayName("[D-010] 앱에 들어가는 폴더에는 가짜 데이터가 없다")
    void 배포되는_앱에_없다() {
        assertThat(getClass().getResource("/db/migration/V1__create_tables.sql")).isNotNull();
        assertThat(getClass().getResource("/db/seed/seed.sql")).isNull();
    }

    @Test
    @DisplayName("[가상데이터 1~4장] 문제, 보기, 단어, 학습자의 수")
    void 콘텐츠와_학습자() throws Exception {
        seed(TODAY);
        assertThat(number("SELECT COUNT(*) FROM question WHERE id <= 24 AND status = 'PUBLISHED'")).isEqualTo(24);
        assertThat(number("SELECT COUNT(*) FROM question WHERE id BETWEEN 101 AND 184")).isEqualTo(84);
        assertThat(strings("SELECT question_no FROM question WHERE status = 'HIDDEN'")).containsExactly("FAKE-0152");
        // 정답인 보기에만 오답 이유가 없다
        assertThat(number("""
                SELECT COUNT(*) FROM question q WHERE NOT (SELECT GROUP_CONCAT(label ORDER BY label) FROM question_choice c WHERE c.question_id = q.id) <=> 'A,B,C,D'
                   OR NOT (SELECT GROUP_CONCAT(label) FROM question_choice c WHERE c.question_id = q.id AND c.wrong_reason IS NULL) <=> q.answer""")).isZero();
        assertThat(strings("""
                SELECT CONCAT(t.name, ' ', q.answer, ' ', c.body) FROM question q JOIN question_type t ON t.id = q.type_id
                JOIN question_choice c ON c.question_id = q.id AND c.label = q.answer WHERE q.id IN (1, 14, 24) ORDER BY q.id"""))
                .containsExactly("품사 B carefully", "전치사 D by", "관용 표현 A in");
        assertThat(number("SELECT COUNT(*) FROM word JOIN word_meaning m ON m.word_id = word.id")).isEqualTo(20);
        // 번호, 유형, 난이도, 정답
        assertThat(strings("SELECT GROUP_CONCAT(CONCAT(type_id, difficulty, answer) ORDER BY id) FROM question WHERE id <= 24")).containsExactly(
                "12B,13C,14B,23A,23D,24C,32B,33D,34A,43B,43C,44D,52A,53D,54B,63C,63A,64D,72C,73A,74D,83C,83B,84A");
        assertThat(strings("SELECT CONCAT(difficulty, ' ', MIN(id), '~', MAX(id)) FROM question WHERE id > 100 GROUP BY difficulty ORDER BY difficulty"))
                .containsExactly("3 101~160", "4 161~184");
        assertThat(number("""
                SELECT COUNT(*) FROM study_item i JOIN question q ON q.id = i.question_id
                WHERE i.type_id_at <> q.type_id OR i.difficulty_at <> q.difficulty""")).isZero();
        assertThat(strings("SELECT CONCAT_WS(' ', question_id, action, reason_kind, acted_at) FROM content_status_log"))
                .containsExactly("152 HIDE WRONG_ANSWER 2027-01-12 13:00:00.000000");
    }

    @Test
    @DisplayName("[가상데이터 4장, 6-2] 가입일, 동의, 목표, 계획, 지난주 확정, 분석")
    void 학습자() throws Exception {
        seed(TODAY);
        assertThat(strings("""
                SELECT CONCAT_WS(' ', a.name, DATE(a.created_at + INTERVAL 9 HOUR), a.ai_consented_at IS NOT NULL,
                       (SELECT COUNT(*) FROM ai_consent_log l WHERE l.account_id = a.id AND l.agreed),
                       COALESCE(g.target_score, '-'), COALESCE(g.exam_date, '-'), COALESCE(g.daily_count, '-'))
                FROM account a LEFT JOIN learning_goal g ON g.account_id = a.id ORDER BY a.id""")).containsExactly(
                "김토익 2027-01-13 1 1 - - -", "이연습 2027-01-07 1 1 700 2027-02-28 -", "박하루 2027-01-11 0 0 750 - -");
        assertThat(number("SELECT COUNT(*) FROM account WHERE password_hash IS NOT NULL")).isZero();
        assertThat(strings("""
                SELECT CONCAT_WS(' ', account_id, week_start, plan_no, daily_count, is_custom, focus_types)
                FROM study_plan ORDER BY account_id, week_start, plan_no""")).containsExactly(
                "2 2027-01-04 1 20 0 []", "2 2027-01-11 1 20 0 []", "2 2027-01-11 2 20 0 [5]", "3 2027-01-11 1 20 0 []");
        assertThat(strings("SELECT CONCAT_WS(' ', account_id, week_start, credited_count, weekly_target) FROM weekly_result"))
                .containsExactly("2 2027-01-04 40 80");
        assertThat(strings("SELECT CONCAT_WS(' ', account_id, kind, target_id, report_date, status) FROM ai_report"))
                .containsExactly("3 ANALYSIS 32 2027-01-12 FALLBACK");
        assertThat(strings("""
                SELECT CONCAT_WS(' | ', fixed_text_json->>'$.summary', fixed_text_json->>'$.points[0].type', fixed_text_json->>'$.points[1].type',
                       JSON_LENGTH(fixed_text_json, '$.points')) FROM ai_report"""))
                .containsExactly("문장 구조와 문맥 어휘는 더 확인해 볼 유형이에요. | 문장 구조 | 문맥 어휘 | 2");
    }

    @Test
    @DisplayName("[가상데이터 5장] 세트마다 낸 수와 푼 수. L2의 01-12 세트는 여섯 문제를 남겼다")
    void 세트() throws Exception {
        seed(TODAY);
        assertThat(strings("""
                SELECT CONCAT_WS(' ', s.account_id, s.study_date, s.seq, s.picked_by, s.requested_count, COUNT(i.id), COUNT(a.id))
                FROM study_set s JOIN study_item i ON i.study_set_id = s.id LEFT JOIN answer a ON a.study_item_id = i.id
                GROUP BY s.id ORDER BY s.id""")).containsExactly(
                "2 2027-01-07 0 RULE 20 20 20", "2 2027-01-08 0 RULE 20 20 20", "2 2027-01-11 0 RULE 20 20 20",
                "2 2027-01-12 0 RULE 20 20 14", "2 2027-01-12 1 FREE 10 10 10",
                "3 2027-01-11 0 RULE 20 20 20", "3 2027-01-12 0 RULE 20 20 20");
        assertThat(strings("""
                SELECT GROUP_CONCAT(i.question_id ORDER BY i.item_order) FROM study_item i LEFT JOIN answer a ON a.study_item_id = i.id
                WHERE a.id IS NULL""")).containsExactly("12,14,15,17,18,21");
    }

    @Test
    @DisplayName("[가상데이터 5장, D-108] 고른 답이 맞힘 여부와 같고 \"모르겠어요\"에는 원인이 없다")
    void 고른_답과_원인() throws Exception {
        seed(TODAY);
        assertThat(number("SELECT COUNT(*) FROM answer a JOIN question q ON q.id = a.question_id WHERE a.is_correct <> (a.choice = q.answer)")).isZero();
        assertThat(number("SELECT COUNT(*) FROM review_answer a JOIN question q ON q.id = a.question_id WHERE a.is_correct <> (a.choice = q.answer)")).isZero();
        assertThat(strings("""
                SELECT CONCAT(account_id, ' ', GROUP_CONCAT(question_id ORDER BY question_id)) FROM answer
                WHERE choice = 'DONT_KNOW' AND cause IS NULL AND NOT is_correct GROUP BY account_id ORDER BY account_id"""))
                .containsExactly("2 113,152", "3 134");
        String causes = """
                SELECT CONCAT(cause, ' ', GROUP_CONCAT(question_id ORDER BY question_id))
                FROM (SELECT COALESCE(c.cause, a.cause) AS cause, a.question_id FROM answer a LEFT JOIN answer_cause c ON c.answer_id = a.id
                      WHERE a.account_id = %d AND a.cause IS NOT NULL) x GROUP BY cause ORDER BY cause""";
        assertThat(strings(causes.formatted(2))).containsExactly("CONCEPT 167", "GRAMMAR 127", "RUSHED 108,178",
                "TRAP 103,107,111,115,130,131,153,168,170,182", "UNKNOWN 124,135,142,155,156,172", "VOCA 117,139");
        assertThat(strings(causes.formatted(3))).containsExactly("GRAMMAR 125", "RUSHED 113", "TRAP 103,127", "UNKNOWN 105", "VOCA 117,136");
        assertThat(strings("SELECT DISTINCT a.cause FROM answer a JOIN answer_cause c ON c.answer_id = a.id"))
                .containsExactly("UNKNOWN");
    }

    @ParameterizedTest(name = "L{0}")
    @CsvSource(delimiter = '|', value = {
            "2 | 품사 9/7, 문장 구조 9/8, 시제 20/15, 준동사 8/7, 전치사 12/5, 접속사 9/4, 문맥 어휘 8/7, 관용 표현 8/7",
            "3 | 품사 5/4, 문장 구조 5/3, 시제 5/4, 준동사 5/5, 전치사 5/4, 접속사 5/4, 문맥 어휘 5/3, 관용 표현 5/5"})
    @DisplayName("[가상데이터 6-2] 숨긴 문제를 뺀 유형별 푼 수와 맞힌 수")
    void 유형별_정답률(long account, String expected) throws Exception {
        seed(TODAY);
        assertThat(typeStats(account, "2027-01-13")).isEqualTo(expected);
    }

    @ParameterizedTest(name = "L{0}")
    @CsvSource(delimiter = '|', value = {
            "2 | TG01 18/15, TG02 28/22, TG03 21/9, TG04 16/14", "3 | TG01 10/7, TG02 10/9, TG03 10/8, TG04 10/8"})
    @DisplayName("[가상데이터 6-2] 유형 묶음의 푼 수와 맞힌 수")
    void 유형_묶음(long account, String expected) throws Exception {
        seed(TODAY);
        assertThat(strings("""
                SELECT GROUP_CONCAT(CONCAT(code, ' ', solved, '/', correct) ORDER BY code SEPARATOR ', ')
                FROM (SELECT g.code, COUNT(*) AS solved, SUM(a.is_correct) AS correct
                      FROM answer a JOIN question q ON q.id = a.question_id JOIN question_type t ON t.id = q.type_id
                      JOIN type_group g ON g.id = t.type_group_id
                      WHERE a.account_id = %d AND q.status = 'PUBLISHED' GROUP BY g.id) x""".formatted(account))).containsExactly(expected);
    }

    @Test
    @DisplayName("[가상데이터 6-2] L2의 지난주까지의 유형별 푼 수와 맞힌 수")
    void 지난주까지의_정답률() throws Exception {
        seed(TODAY);
        assertThat(typeStats(2, "2027-01-11")).isEqualTo(
                "품사 5/4, 문장 구조 5/4, 시제 5/2, 준동사 5/4, 전치사 5/2, 접속사 5/3, 문맥 어휘 5/4, 관용 표현 5/4");
    }

    @ParameterizedTest(name = "L{0}")
    @CsvSource(delimiter = '|', value = {
            "2 | 44 | 33 | 34 | 1218 | TRAP 10, UNKNOWN 6, RUSHED 2, VOCA 2, CONCEPT 1, GRAMMAR 1 | 7,6,7,7,9,6,7,8",
            "3 | 40 | 32 | 40 | 1043 | TRAP 2, VOCA 2, GRAMMAR 1, RUSHED 1, UNKNOWN 1 | 8,8,8,8"})
    @DisplayName("[가상데이터 6-2] 이번 주 숫자, 틀린 원인, 10문제마다 맞힌 수")
    void 이번_주_숫자(long account, int solved, int correct, int credited, int seconds, String causes, String blocks) throws Exception {
        seed(TODAY);
        String week = " a.account_id = " + account + " AND a.answered_at >= '2027-01-10 15:00:00'";
        assertThat(number("SELECT COUNT(*) FROM answer a WHERE" + week)).isEqualTo(solved);
        assertThat(number("SELECT COUNT(*) FROM answer a JOIN question q ON q.id = a.question_id WHERE q.status = 'PUBLISHED' AND a.is_correct AND" + week))
                .isEqualTo(correct);
        assertThat(number("""
                SELECT COUNT(*) FROM answer a JOIN study_item i ON i.id = a.study_item_id JOIN study_set s ON s.id = i.study_set_id
                WHERE s.seq = 0 AND""" + week)).isEqualTo(credited);
        assertThat(number("""
                SELECT (SELECT SUM(a.elapsed_ms) FROM answer a WHERE%1$s)
                     + (SELECT SUM(a.elapsed_ms) FROM (SELECT r.account_id, x.elapsed_ms, x.answered_at FROM review_answer x JOIN review r ON r.id = x.review_id) a WHERE%1$s)
                     + (SELECT COALESCE(SUM(a.elapsed_ms), 0) FROM (SELECT s.account_id, x.elapsed_ms, x.answered_at FROM word_item x JOIN word_set s ON s.id = x.word_set_id) a WHERE%1$s)
                """.formatted(week))).isEqualTo(seconds * 1000);
        assertThat(strings("""
                SELECT GROUP_CONCAT(CONCAT(cause, ' ', n) ORDER BY n DESC, cause SEPARATOR ', ')
                FROM (SELECT COALESCE(c.cause, a.cause) AS cause, COUNT(*) AS n
                      FROM answer a JOIN question q ON q.id = a.question_id LEFT JOIN answer_cause c ON c.answer_id = a.id
                      WHERE a.account_id = %d AND a.cause IS NOT NULL AND q.status = 'PUBLISHED' GROUP BY 1) x""".formatted(account)))
                .containsExactly(causes);
        assertThat(strings("""
                SELECT GROUP_CONCAT(correct ORDER BY block) FROM (
                    SELECT (question_id - 101) DIV 10 AS block, SUM(is_correct) AS correct, COUNT(*) AS n
                    FROM answer WHERE account_id = %d GROUP BY 1) x WHERE n = 10""".formatted(account))).containsExactly(blocks);
    }

    @Test
    @DisplayName("[5-9] 10문제에서 80% 이상이면 다음 문제부터 수준이 오르고 L2와 L3은 지금 5다")
    void 수준() throws Exception {
        seed(TODAY);
        String changes = """
                SELECT CONCAT(level_at, ':', MIN(question_id)) FROM answer WHERE account_id = %d GROUP BY level_at ORDER BY level_at""";
        assertThat(strings(changes.formatted(2))).containsExactly("3:101", "4:151", "5:181");
        assertThat(strings(changes.formatted(3))).containsExactly("3:101", "4:111", "5:121");
        assertThat(strings("SELECT CONCAT(account_id, ':', level) FROM learner_level ORDER BY account_id")).containsExactly("2:5", "3:5");
    }

    @Test
    @DisplayName("[가상데이터 6-3] 숨긴 문제를 뺀 복습의 단계, 회차, 다음 복습일")
    void 복습() throws Exception {
        seed(TODAY);
        String reviews = """
                SELECT CONCAT(GROUP_CONCAT(question_id ORDER BY question_id), ' ', stage, ' ', round, ' ', DATE_FORMAT(next_review_on, '%%m-%%d'))
                FROM review r JOIN question q ON q.id = r.question_id WHERE account_id = %d AND q.status = 'PUBLISHED'
                GROUP BY next_review_on, stage, round ORDER BY next_review_on, stage DESC, round DESC""";
        assertThat(strings(reviews.formatted(2))).containsExactly(
                "130,131,135,139 1 1 01-09", "103,107,111,113 2 2 01-11", "117 1 2 01-12", "142,153,155,156 1 1 01-12",
                "167,168,170,172,178,182 1 1 01-13", "108 2 3 01-14", "115,124,127 2 2 01-14");
        assertThat(strings(reviews.formatted(3))).containsExactly(
                "117 1 2 01-13", "125,127,134,136 1 1 01-13", "103,105,113 2 2 01-15");
        assertThat(number("SELECT COUNT(*) FROM review WHERE question_id = 152 AND account_id = 2")).isEqualTo(1);
    }

    @Test
    @DisplayName("[D-065] 그날 낸 복습은 복습일이 이른 것부터 5개이고 이행률은 5/5, 5/5, 0/5, 4/4다")
    void 오늘_복습() throws Exception {
        seed(TODAY);
        assertThat(strings("""
                SELECT CONCAT(t.account_id, ' ', DATE_FORMAT(t.study_date, '%m-%d'), ' ', GROUP_CONCAT(t.question_id ORDER BY t.pick_order), ' ', COUNT(a.id))
                FROM today_review t LEFT JOIN review_answer a
                  ON a.review_id = t.review_id AND DATE(a.answered_at + INTERVAL 9 HOUR) = t.study_date
                GROUP BY t.account_id, t.study_date ORDER BY t.account_id, t.study_date""")).containsExactly(
                "2 01-08 103,107,108,111,113 5", "2 01-11 115,117,108,124,127 5", "2 01-12 130,131,135,139,103 0", "3 01-12 103,105,113,117 4");
    }

    @Test
    @DisplayName("[가상데이터 4장] L2는 W03, W06, W08만 틀렸다")
    void 어휘() throws Exception {
        seed(TODAY);
        assertThat(strings("SELECT DISTINCT CONCAT(question_kind, switched_to_meaning) FROM word_item")).containsExactly("MEANING0");
        assertThat(strings("SELECT word_id FROM word_item WHERE NOT is_correct ORDER BY word_id")).containsExactly("3", "6", "8");
        // 정답 기호의 보기가 그 단어의 뜻이다
        assertThat(number("""
                SELECT COUNT(*) FROM word_item i JOIN word_meaning m ON m.word_id = i.word_id
                WHERE JSON_UNQUOTE(JSON_EXTRACT(i.choices, CONCAT('$.', i.answer))) = m.meaning""")).isEqualTo(10);
        // 단계, 다음 복습일, 단어 번호
        assertThat(strings("""
                SELECT CONCAT(stage, ' ', DATE_FORMAT(next_review_on, '%m-%d'), ' ', GROUP_CONCAT(word_id ORDER BY word_id))
                FROM word_review GROUP BY stage, next_review_on ORDER BY stage"""))
                .containsExactly("1 01-13 3,6,8", "3 01-19 1,2,4,5,7,9,10");
    }

    @ParameterizedTest(name = "오늘 {0} → 마지막 학습일 {1}")
    @CsvSource({"2027-01-19, 2027-01-12", "2027-01-20, 2027-01-19", "2027-01-12, 2027-01-05", "2026-12-31, 2026-12-29"})
    @DisplayName("[가상데이터 1장] 날짜는 가장 최근 수요일에 맞춰 7일 단위로 옮긴다")
    void 날짜를_옮긴다(String today, String lastStudyDate) throws Exception {
        seed(today);
        assertThat(strings("SELECT MAX(study_date) FROM study_set")).containsExactly(lastStudyDate);
    }

    @Test
    @DisplayName("[가상데이터 1장] 모든 날짜와 시각을 함께 옮긴다")
    void 모든_날짜를_옮긴다() throws Exception {
        seed(TODAY);
        List<String> shifted = dates("INTERVAL 7 DAY");
        seed("2027-01-20");
        assertThat(dates("INTERVAL 0 DAY")).hasSizeGreaterThan(20).isEqualTo(shifted);
    }

    @ParameterizedTest(name = "지금 {0} UTC → 마지막 학습일 {1}")
    @CsvSource({"2027-01-19T14:59:59Z, 2027-01-12", "2027-01-19T15:00:00Z, 2027-01-19"})
    @DisplayName("[D-009] 오늘을 정하지 않으면 지금의 한국 날짜를 쓴다")
    void 한국_날짜를_쓴다(Instant now, String lastStudyDate) throws Exception {
        seedWith("SET timestamp = " + now.getEpochSecond());
        assertThat(strings("SELECT MAX(study_date) FROM study_set")).containsExactly(lastStudyDate);
    }

    private void seed(String today) throws Exception {
        seedWith("SET @seed_today = '" + today + "'");
    }

    private void seedWith(String setting) throws Exception {
        withOwnConnection(connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.execute(setting);
            }
            ScriptUtils.executeSqlScript(connection, new EncodedResource(new FileSystemResource(SEED), "UTF-8"));
        });
    }

    /** 바꾼 설정이나 멈춘 자리가 다른 테스트로 넘어가지 않게, 쓴 연결은 돌려주지 않고 끊는다. */
    private void withOwnConnection(ThrowingConsumer<Connection> work) throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            try {
                work.accept(connection);
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            } finally {
                dataSource.unwrap(HikariDataSource.class).evictConnection(connection);
            }
        }
    }

    /** 날짜가 든 모든 칸의 가장 이른 값과 늦은 값 */
    private List<String> dates(String shift) {
        return jdbc.queryForList("""
                SELECT table_name AS t, column_name AS c FROM information_schema.columns
                WHERE table_schema = DATABASE() AND data_type IN ('date', 'datetime') AND table_name <> 'flyway_schema_history'
                ORDER BY 1, 2""").stream()
                .map(column -> strings("SELECT CONCAT('%2$s.%1$s ', MIN(%1$s) + %3$s, ' ', MAX(%1$s) + %3$s) FROM %2$s"
                        .formatted(column.get("c"), column.get("t"), shift)).getFirst())
                .filter(Objects::nonNull).toList();
    }

    private String typeStats(long account, String before) {
        return strings("""
                SELECT GROUP_CONCAT(CONCAT(name, ' ', solved, '/', correct) ORDER BY sort_order SEPARATOR ', ')
                FROM (SELECT t.name, t.sort_order, COUNT(*) AS solved, SUM(a.is_correct) AS correct
                      FROM answer a JOIN question q ON q.id = a.question_id JOIN question_type t ON t.id = q.type_id
                      WHERE a.account_id = %d AND q.status = 'PUBLISHED' AND a.answered_at < TIMESTAMP('%s') - INTERVAL 9 HOUR
                      GROUP BY t.id) x""".formatted(account, before)).getFirst();
    }

    private List<Integer> rowCounts() {
        return jdbc.queryForList(TABLES + " ORDER BY table_name", String.class).stream()
                .map(table -> number("SELECT COUNT(*) FROM " + table)).toList();
    }

    private int number(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    private List<String> strings(String sql) {
        return jdbc.queryForList(sql, String.class);
    }
}
