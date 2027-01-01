package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ready.toeic.content.application.usecase.LessonContent;
import com.ready.toeic.content.application.usecase.LessonUseCase;
import com.ready.toeic.content.domain.entity.ContentStatusLogRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 문제, 단어, 개념 자료는 모두 지어낸 것이다 (D-010). */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ContentAdminDbTest {

    static final String HIDE = "{\"status\":\"HIDDEN\",\"reasonCode\":\"WRONG_ANSWER\",\"reason\":\" 보기 두 개가 정답이 됨 \"}";
    static final String PUBLISH = "{\"status\":\"PUBLISHED\",\"reason\":\"확인해 보니 맞음\"}";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    LessonUseCase lessons;

    @MockitoSpyBean
    ContentStatusLogRepository logs;

    TestRows rows;
    long typeId;
    String type;
    long question;
    long word;
    long lesson;

    @BeforeEach
    void setUp() {
        rows = new TestRows(jdbc);
        typeId = rows.type();
        type = rows.strings("SELECT name FROM question_type WHERE id = " + typeId).getFirst();
        question = rows.question(typeId, null);
        rows.insert("question_choice", "question_id", question, "label", "B", "body", "in", "wrong_reason", "가짜 이유 B", "choice_trap", "UNKNOWN");
        rows.insert("question_choice", "question_id", question, "label", "A", "body", "on", "choice_trap", "UNKNOWN");
        word = rows.word();
        rows.insert("word_meaning", "word_id", word, "seq", 1, "meaning", "가짜 뜻", "example", "A fake example.", "example_meaning", "가짜 예문의 뜻");
        rows.insert("word_meaning", "word_id", word, "seq", 2, "meaning", "두 번째 뜻");
        lesson = lesson("가짜 제목");
    }

    @Test
    @DisplayName("[API 8-1] 문제 목록은 번호가 작은 것부터이고 정답과 해설의 칸이 없다. 문제 오류는 열린 것만 센다")
    void 문제_목록() throws Exception {
        long second = rows.question(typeId, null);
        report(question, null);
        report(question, null);
        report(question, TestRows.AT);

        call(get("/api/admin/questions").param("type", type)).andExpect(status().isOk()).andExpect(content().json("""
                {"items":[%s,%s],"page":0,"hasNext":false}""".formatted(summary(question, 2), summary(second, 0)), JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("[API 8-1] 파트, 유형, 상태로 거르고 함께 쓸 수 있다")
    void 거르기() throws Exception {
        long hidden = rows.question(typeId, null);
        jdbc.update("UPDATE question SET status = 'HIDDEN' WHERE id = ?", hidden);
        long part6 = rows.question(rows.type(6), rows.group());

        assertOnly(get("/api/admin/questions").param("type", type).param("status", "HIDDEN"), hidden);
        assertOnly(get("/api/admin/questions").param("type", type).param("status", "PUBLISHED").param("part", "5"), question);
        assertEmpty(get("/api/admin/questions").param("type", type).param("part", "6"));
        assertEmpty(get("/api/admin/questions").param("type", "없는 유형"));
        call(get("/api/admin/questions").param("part", "6").param("size", "50"))
                .andExpect(jsonPath("$.items[?(@.questionId == %d)]".formatted(part6)).exists()).andExpect(jsonPath("$.items[?(@.part != 6)]").isEmpty());
    }

    @Test
    @DisplayName("[API 1-2] 쪽을 나누고, 끝을 지난 쪽은 아주 큰 수여도 빈 목록이다")
    void 쪽() throws Exception {
        long second = rows.question(typeId, null);
        long third = rows.question(typeId, null);

        call(get("/api/admin/questions").param("type", type).param("size", "2")).andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.items.length()").value(2)).andExpect(jsonPath("$.items[1].questionId").value(second));
        call(get("/api/admin/questions").param("type", type).param("size", "2").param("page", "1")).andExpect(jsonPath("$.hasNext").value(false))
                .andExpect(jsonPath("$.page").value(1)).andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].questionId").value(third));
        for (String path : List.of("/api/admin/questions", "/api/admin/words", "/api/admin/lessons")) {
            for (int page : new int[] {90_000, Integer.MAX_VALUE}) {
                call(get(path).param("page", "" + page)).andExpect(status().isOk())
                        .andExpect(content().json("{\"items\":[],\"page\":%d,\"hasNext\":false}".formatted(page), JsonCompareMode.STRICT));
            }
        }
    }

    @ParameterizedTest
    @DisplayName("[API 1-2] 쪽의 값이 범위 밖이거나 모르는 값으로 거르면 400이고 그 칸을 알린다")
    @CsvSource({"questions, page, -1", "questions, size, 0", "questions, size, 51", "questions, status, DRAFT", "questions, part, five",
            "words, page, -1", "words, size, 0", "words, size, 51", "words, status, DRAFT",
            "lessons, page, -1", "lessons, size, 0", "lessons, size, 51", "lessons, status, DRAFT"})
    void 틀린_쪽(String path, String name, String value) throws Exception {
        call(get("/api/admin/" + path).param(name, value)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fields.length()").value(1)).andExpect(jsonPath("$.fields[0].name").value(name));
    }

    @Test
    @DisplayName("[API 8-1] 문제 하나에는 정답과 해설이 있고, 푼 사람의 수는 학습과 이어지기 전이라 null이다")
    void 문제_하나() throws Exception {
        report(question, null);
        call(get("/api/admin/questions/" + question)).andExpect(status().isOk()).andExpect(content().json("""
                {"questionId":%d,"code":"%s","part":5,"type":"%s","level":3,"source":"PARTNER","status":"PUBLISHED","sentence":"가짜 문장",
                 "choices":{"A":"on","B":"in"},"answer":"A","explanation":"가짜 해설","choiceReasons":{"B":"가짜 이유 B"},"translation":null,
                 "provider":"가짜","permissionStatus":"ALLOWED","hidden":null,"replacementCode":null,"solvedCount":null,"openReportCount":1,"version":0}"""
                .formatted(question, code(question), type), JsonCompareMode.STRICT));
        call(get("/api/admin/questions/999999999")).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("[API 8-1] 숨기고 다시 공개하면 버전이 1씩 늘고 누가, 언제, 왜 했는지 남는다. 응답에는 누구인지 없다")
    void 문제를_숨기고_다시_공개한다() throws Exception {
        String hidden = change("questions", question, HIDE).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("HIDDEN"))
                .andExpect(jsonPath("$.version").value(1)).andExpect(jsonPath("$.hidden.length()").value(3))
                .andExpect(jsonPath("$.hidden.reasonCode").value("WRONG_ANSWER")).andExpect(jsonPath("$.hidden.reason").value("보기 두 개가 정답이 됨"))
                .andExpect(jsonPath("$.hidden.at").value(matchesPattern("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d\\+09:00")))
                .andReturn().getResponse().getContentAsString();
        call(get("/api/admin/questions/" + question)).andExpect(content().json(hidden, JsonCompareMode.STRICT));
        change("questions", question, PUBLISH).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.version").value(2)).andExpect(jsonPath("$.hidden").value((Object) null));
        change("questions", question, HIDE.replace("WRONG_ANSWER", "RIGHTS")).andExpect(jsonPath("$.hidden.reasonCode").value("RIGHTS"));

        assertThat(rows.strings("""
                SELECT CONCAT_WS(' | ', action, IFNULL(reason_kind, '없음'), reason, acted_by, ABS(TIMESTAMPDIFF(SECOND, acted_at, UTC_TIMESTAMP())) < 60)
                FROM content_status_log WHERE question_id = %d ORDER BY id""".formatted(question))).containsExactly(
                "HIDE | WRONG_ANSWER | 보기 두 개가 정답이 됨 | 12 | 1", "PUBLISH | 없음 | 확인해 보니 맞음 | 12 | 1", "HIDE | RIGHTS | 보기 두 개가 정답이 됨 | 12 | 1");
    }

    @Test
    @DisplayName("[D02] 이미 그 상태면 409이고, 고친 문제로 바꿨거나 허락받지 않은 것은 다시 공개하지 못한다. 기록도 남지 않는다")
    void 할_수_없는_변경() throws Exception {
        assertConflict("questions", question, PUBLISH);
        assertConflict("words", word, PUBLISH);
        assertConflict("lessons", lesson, PUBLISH);

        long replaced = rows.question(typeId, null);
        jdbc.update("UPDATE question SET status = 'HIDDEN', replaced_by_id = ? WHERE id = ?", question, replaced);
        assertConflict("questions", replaced, PUBLISH);
        call(get("/api/admin/questions/" + replaced)).andExpect(jsonPath("$.replacementCode").value(code(question)));

        for (String permission : List.of("STOPPED", "UNCHECKED")) {
            jdbc.update("UPDATE question SET status = 'HIDDEN', permission_status = ? WHERE id = ?", permission, question);
            jdbc.update("UPDATE word SET status = 'HIDDEN', permission_status = ? WHERE id = ?", permission, word);
            jdbc.update("UPDATE lesson SET status = 'HIDDEN', permission_status = ? WHERE id = ?", permission, lesson);
            assertConflict("questions", question, PUBLISH);
            assertConflict("words", word, PUBLISH);
            assertConflict("lessons", lesson, PUBLISH);
        }
        assertConflict("questions", question, HIDE);
        assertConflict("words", word, HIDE);
        assertConflict("lessons", lesson, HIDE);

        change("questions", 999_999_999, HIDE).andExpect(status().isNotFound());
        change("words", 999_999_999, HIDE).andExpect(status().isNotFound());
        change("lessons", 999_999_999, HIDE).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("[D02] 허락이 중지된 것도 숨길 수는 있다")
    void 허락이_중지된_것을_숨긴다() throws Exception {
        jdbc.update("UPDATE question SET permission_status = 'STOPPED' WHERE id = ?", question);
        jdbc.update("UPDATE word SET permission_status = 'STOPPED' WHERE id = ?", word);
        jdbc.update("UPDATE lesson SET permission_status = 'STOPPED' WHERE id = ?", lesson);
        change("questions", question, HIDE).andExpect(status().isOk()).andExpect(jsonPath("$.permissionStatus").value("STOPPED"));
        change("words", word, HIDE).andExpect(status().isOk());
        change("lessons", lesson, HIDE).andExpect(status().isOk());
    }

    @ParameterizedTest(name = "{0} → {1}")
    @DisplayName("[API 8-1] 틀린 값은 칸마다 알리고 바꾸지 않는다")
    @CsvSource(delimiter = '|', textBlock = """
            {}                                                              | status,reason
            {"status":"HIDDEN","reason":" "}                                | reasonCode,reason
            {"status":"HIDDEN","reasonCode":"OTHER","reason":"\\u00a0\\u200b"} | reason
            {"status":"HIDDEN","reasonCode":"NONE","reason":"이유"}         | reasonCode
            {"status":"DRAFT","reason":"이유"}                              | status
            {"status":1,"reasonCode":"OTHER","reason":"이유"}               | status
            {"status":"HIDDEN","reasonCode":0,"reason":"이유"}              | reasonCode
            {"status":"PUBLISHED","reasonCode":"OTHER","reason":"이유"}     | reasonCode
            """)
    void 틀린_값(String body, String names) throws Exception {
        change("questions", question, body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fields[*].name").value(contains(names.split(","))));
        assertUnchanged("questions", question);
    }

    @Test
    @DisplayName("[API 8-1] 이유는 앞뒤 공백을 빼고 200자까지이고 한 때와 함께 남긴다. 단어와 개념 자료에는 이유의 종류를 받지 않는다")
    void 이유의_길이() throws Exception {
        for (String path : List.of("questions", "words", "lessons")) {
            long id = id(path);
            String body = "{\"status\":\"HIDDEN\",\"reasonCode\":\"OTHER\",\"reason\":\"%s\"}";
            change(path, id, body.formatted("😀".repeat(201))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields[0].name").value("reason"));
            assertUnchanged(path, id);
            change(path, id, body.formatted(" " + "😀".repeat(200) + " ")).andExpect(status().isOk());
            assertThat(rows.count("content_status_log", path.substring(0, path.length() - 1) + "_id = ? AND CHAR_LENGTH(reason) = 200"
                    + " AND acted_at > UTC_TIMESTAMP() - INTERVAL 1 HOUR", id)).isEqualTo(1);
        }
        assertThat(rows.count("content_status_log", "word_id = ? AND reason_kind IS NULL", word)).isEqualTo(1);
        assertThat(rows.count("content_status_log", "lesson_id = ? AND reason_kind IS NULL", lesson)).isEqualTo(1);
    }

    @ParameterizedTest
    @DisplayName("[D02] 둘이 함께 숨겨도 한 번만 바뀌고 기록도 하나다")
    @ValueSource(strings = {"questions", "words", "lessons"})
    void 함께_숨긴다(String path) throws Exception {
        long id = id(path);
        CyclicBarrier start = new CyclicBarrier(2);
        Callable<Integer> hide = () -> {
            start.await();
            return change(path, id, HIDE).andReturn().getResponse().getStatus();
        };
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(hide);
            var second = pool.submit(hide);
            assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(200, 409);
        }
        assertThat(countLogs(path, id)).isEqualTo(1);
    }

    @ParameterizedTest
    @DisplayName("[docs#172] 작업 기록을 남기지 못하면 상태도 바뀌지 않는다")
    @ValueSource(strings = {"questions", "words", "lessons"})
    void 기록이_실패(String path) throws Exception {
        long id = id(path);
        doThrow(new IllegalStateException("가짜 오류")).when(logs).save(any());
        change(path, id, HIDE).andExpect(status().isInternalServerError());
        assertUnchanged(path, id);
    }

    @Test
    @DisplayName("[API 8-4] 단어 목록은 최근에 등록한 것부터이고 첫 번째 뜻만 준다. 숨기고 다시 공개하면 기록이 남는다")
    void 단어() throws Exception {
        String item = """
                {"wordId":%d,"word":"%s","meaning":"가짜 뜻","example":"A fake example.","exampleMeaning":"가짜 예문의 뜻","level":2,
                 "status":"%s","permissionStatus":"ALLOWED"}""";
        String name = rows.strings("SELECT word FROM word WHERE id = " + word).getFirst();
        long newer = rows.insert("word", "word", TestRows.unique(), "provider", "가짜", "permission_status", "ALLOWED", "status", "PUBLISHED");
        rows.insert("word_meaning", "word_id", newer, "seq", 1, "meaning", "새 뜻");

        call(get("/api/admin/words").param("size", "2")).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].wordId").value(newer))
                .andExpect(jsonPath("$.items[0].level").value((Object) null)).andExpect(jsonPath("$.items[1].wordId").value(word));
        change("words", word, "{\"status\":\"HIDDEN\",\"reason\":\"뜻이 틀림\"}").andExpect(status().isOk())
                .andExpect(content().json(item.formatted(word, name, "HIDDEN"), JsonCompareMode.STRICT));
        call(get("/api/admin/words").param("status", "HIDDEN").param("size", "1")).andExpect(jsonPath("$.items[0].wordId").value(word));
        call(get("/api/admin/words").param("status", "PUBLISHED").param("size", "50")).andExpect(jsonPath("$.items[?(@.wordId == %d)]".formatted(word)).isEmpty());
        change("words", word, PUBLISH).andExpect(status().isOk())
                .andExpect(content().json(item.formatted(word, name, "PUBLISHED"), JsonCompareMode.STRICT));

        assertThat(rows.strings("SELECT CONCAT_WS(' | ', action, reason, acted_by) FROM content_status_log WHERE word_id = %d ORDER BY id".formatted(word)))
                .containsExactly("HIDE | 뜻이 틀림 | 12", "PUBLISH | 확인해 보니 맞음 | 12");
    }

    @Test
    @DisplayName("[API 8-4] 개념 자료 목록은 최근에 등록한 것부터이다. 숨긴 것은 학습에 주지 않고, 다시 공개하면 준다")
    void 개념_자료() throws Exception {
        String item = """
                {"lessonId":%d,"part":5,"type":"%s","title":"가짜 제목","body":"가짜 본문","status":"%s","permissionStatus":"ALLOWED"}""";
        long newer = lesson("새 제목");
        LessonContent shown = new LessonContent(lesson, 5, typeId, "가짜 제목", "가짜 본문");

        call(get("/api/admin/lessons").param("size", "2")).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].lessonId").value(newer))
                .andExpect(jsonPath("$.items[1].lessonId").value(lesson));
        long part6 = rows.insert("lesson", "part", 6, "type_id", rows.type(6), "title", "가짜 제목", "body", "가짜 본문", "provider", "가짜",
                "permission_status", "ALLOWED", "status", "PUBLISHED");
        call(get("/api/admin/lessons").param("size", "1")).andExpect(jsonPath("$.items[0].lessonId").value(part6))
                .andExpect(jsonPath("$.items[0].part").value(6));
        assertThat(lessons.findLessons(List.of(typeId))).extracting(LessonContent::lessonId).containsExactly(lesson, newer);
        assertThat(lessons.findLesson(lesson)).contains(shown);

        change("lessons", lesson, "{\"status\":\"HIDDEN\",\"reason\":\"설명이 틀림\"}").andExpect(status().isOk())
                .andExpect(content().json(item.formatted(lesson, type, "HIDDEN"), JsonCompareMode.STRICT));
        call(get("/api/admin/lessons").param("status", "HIDDEN").param("size", "1")).andExpect(jsonPath("$.items[0].lessonId").value(lesson));
        assertThat(lessons.findLessons(List.of(typeId))).extracting(LessonContent::lessonId).containsExactly(newer);
        assertThat(lessons.findLesson(lesson)).isEmpty();
        call(get("/api/admin/lessons").param("status", "PUBLISHED").param("size", "2")).andExpect(jsonPath("$.items[0].lessonId").value(part6))
                .andExpect(jsonPath("$.items[1].lessonId").value(newer));

        change("lessons", lesson, PUBLISH).andExpect(status().isOk())
                .andExpect(content().json(item.formatted(lesson, type, "PUBLISHED"), JsonCompareMode.STRICT));
        assertThat(lessons.findLesson(lesson)).contains(shown);
        assertThat(rows.strings("SELECT CONCAT_WS(' | ', action, reason, acted_by) FROM content_status_log WHERE lesson_id = %d ORDER BY id".formatted(lesson)))
                .containsExactly("HIDE | 설명이 틀림 | 12", "PUBLISH | 확인해 보니 맞음 | 12");
    }

    @Test
    @DisplayName("[내부 인터페이스 I02] 다른 유형의 자료는 빠지고, 없는 번호와 빈 목록은 빈 값이다")
    void 개념_자료를_읽는다() {
        long part6 = rows.type(6);
        assertThat(lessons.findLessons(List.of(part6))).isEmpty();
        long other = rows.insert("lesson", "part", 6, "type_id", part6, "title", "가짜 제목", "body", "가짜 본문", "provider", "가짜",
                "permission_status", "ALLOWED", "status", "PUBLISHED");
        assertThat(lessons.findLessons(List.of(part6, typeId))).containsExactly(new LessonContent(lesson, 5, typeId, "가짜 제목", "가짜 본문"),
                new LessonContent(other, 6, part6, "가짜 제목", "가짜 본문"));
        assertThat(lessons.findLessons(List.of())).isEmpty();
        assertThat(lessons.findLesson(999_999_999)).isEmpty();
    }

    @Test
    @DisplayName("[API 1-8] 로그인 안 함은 401, 학습자와 운영 관리자는 403이고 바꾸지 않는다")
    void 권한() throws Exception {
        for (String path : List.of("questions", "words", "lessons")) {
            long id = id(path);
            for (var request : List.of(get("/api/admin/" + path), patch("/api/admin/" + path + "/" + id).contentType(MediaType.APPLICATION_JSON).content(HIDE))) {
                mvc.perform(request.with(csrf())).andExpect(status().isUnauthorized());
            }
            for (String role : List.of("LEARNER", "OPS_ADMIN")) {
                call(get("/api/admin/" + path), role).andExpect(status().isForbidden());
                call(get("/api/admin/questions/" + question), role).andExpect(status().isForbidden());
                call(patch("/api/admin/" + path + "/" + id).content(HIDE), role).andExpect(status().isForbidden());
            }
            assertUnchanged(path, id);
        }
        mvc.perform(get("/api/admin/questions/" + question)).andExpect(status().isUnauthorized());
    }

    private void report(long questionId, LocalDateTime closedAt) {
        rows.insert("question_report", "question_id", questionId, "reason", "WRONG_ANSWER", "reported_at", TestRows.AT, "closed_at", closedAt);
    }

    private String code(long questionId) {
        return rows.strings("SELECT question_no FROM question WHERE id = " + questionId).getFirst();
    }

    private String summary(long questionId, int openReportCount) {
        return """
                {"questionId":%d,"code":"%s","part":5,"type":"%s","level":3,"source":"PARTNER","status":"PUBLISHED","sentence":"가짜 문장",
                 "openReportCount":%d}""".formatted(questionId, code(questionId), type, openReportCount);
    }

    private void assertEmpty(MockHttpServletRequestBuilder request) throws Exception {
        call(request).andExpect(status().isOk()).andExpect(jsonPath("$.items").isEmpty());
    }

    private void assertOnly(MockHttpServletRequestBuilder request, long id) throws Exception {
        call(request).andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].questionId").value(id));
    }

    private void assertConflict(String path, long id, String body) throws Exception {
        int before = countLogs(path, id);
        change(path, id, body).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_QUESTION_STATUS"));
        assertThat(countLogs(path, id)).isEqualTo(before);
    }

    private void assertUnchanged(String path, long id) {
        assertThat(rows.count(table(path), "id = ? AND status = 'PUBLISHED'", id)).isEqualTo(1);
        assertThat(countLogs(path, id)).isZero();
    }

    private int countLogs(String path, long id) {
        return rows.count("content_status_log", table(path) + "_id = ?", id);
    }

    /** words → word */
    private static String table(String path) {
        return path.substring(0, path.length() - 1);
    }

    private long id(String path) {
        return switch (path) {
            case "words" -> word;
            case "lessons" -> lesson;
            default -> question;
        };
    }

    private long lesson(String title) {
        return rows.insert("lesson", "part", 5, "type_id", typeId, "title", title, "body", "가짜 본문", "provider", "가짜",
                "permission_status", "ALLOWED", "status", "PUBLISHED");
    }

    private ResultActions change(String path, long id, String body) throws Exception {
        return call(patch("/api/admin/" + path + "/" + id).content(body));
    }

    private ResultActions call(MockHttpServletRequestBuilder request) throws Exception {
        return call(request, "CONTENT_ADMIN");
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String role) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).with(csrf())
                .with(authentication(UsernamePasswordAuthenticationToken.authenticated(12L, null, AuthorityUtils.createAuthorityList("ROLE_" + role)))));
    }
}
