package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** 개념 자료는 모두 지어낸 것이다 (D-010). 파일 전체의 오류와 동시 등록은 문제와 같은 코드라 QuestionImportDbTest에서 본다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class LessonImportDbTest {

    static final String HEADER = "part,type,title,body,provider,permission_status\n";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    TestRows rows;
    String title;
    int lessonsBefore;
    int filesBefore;

    @BeforeEach
    void setUp() {
        rows = new TestRows(jdbc);
        title = "Fake" + UUID.randomUUID();
        count();
    }

    @Test
    @DisplayName("[API 8-4] 등록하면 파일의 순서대로 바로 공개되고, HTML과 수식도 글자 그대로 담긴다. 유형이 다르면 제목이 같아도 된다")
    void 등록한다() throws Exception {
        upload(HEADER + "5,전치사," + title + ",\"<b>on</b>,\n=1+1\",가짜 제공처,허용\n5,시제," + title + ",가짜 본문,가짜 제공처,허용\n")
                .andExpect(status().isOk()).andExpect(jsonPath("$.fileName").value("fake.csv")).andExpect(jsonPath("$.importedCount").value(2));

        assertThat(rows.strings("""
                SELECT CONCAT_WS(' | ', l.part, t.part, t.name, l.body, l.provider, l.permission_status, l.status, f.kind, f.uploaded_by)
                FROM lesson l JOIN question_type t ON t.id = l.type_id JOIN import_file f ON f.id = l.import_file_id
                WHERE l.title = '%s' ORDER BY l.id""".formatted(title))).containsExactly(
                "5 | 5 | 전치사 | <b>on</b>,\n=1+1 | 가짜 제공처 | ALLOWED | PUBLISHED | LESSON | 12",
                "5 | 5 | 시제 | 가짜 본문 | 가짜 제공처 | ALLOWED | PUBLISHED | LESSON | 12");
    }

    @ParameterizedTest(name = "{0} → {1}")
    @DisplayName("[D02] 마지막 줄만 틀려도 0건이고, 틀린 칸의 이름과 까닭을 알린다")
    @CsvSource(delimiter = '|', textBlock = """
            ,전치사,새 제목,본문,제공처,허용       | part              | 꼭 필요한 값이에요.
            8,전치사,새 제목,본문,제공처,허용      | part              | 파트는 1~7 가운데 하나여야 해요.
            5,,새 제목,본문,제공처,허용            | type              | 꼭 필요한 값이에요.
            5,없는 유형,새 제목,본문,제공처,허용   | type              | 그 파트의 유형 목록에 없는 이름이에요.
            1,전치사,새 제목,본문,제공처,허용      | type              | 그 파트의 유형 목록에 없는 이름이에요.
            5,전치사,,본문,제공처,허용             | title             | 꼭 필요한 값이에요.
            5,전치사,새 제목,,제공처,허용          | body              | 꼭 필요한 값이에요.
            5,전치사,새 제목,본문,,허용            | provider          | 꼭 필요한 값이에요.
            5,전치사,새 제목,본문,제공처,확인 전   | permission_status | 사용 허락을 받은 자료만 등록할 수 있어요.
            5,전치사,새 제목,본문,제공처,중지      | permission_status | 사용 허락을 받은 자료만 등록할 수 있어요.
            """)
    void 틀린_칸(String line, String column, String message) throws Exception {
        assertRejected(HEADER + "5,전치사," + title + ",본문,제공처,허용\n" + line, "[{\"row\":3,\"name\":\"%s\",\"message\":\"%s\"}]".formatted(column, message));
    }

    @Test
    @DisplayName("[DB설계] 글자 수는 제목 500자, 제공처 100자, 본문 65,535바이트까지다")
    void 글자_수() throws Exception {
        assertRejected(HEADER + "5,전치사," + "가".repeat(501) + "," + "a".repeat(65_536) + "," + "가".repeat(101) + ",허용", """
                [{"row":2,"name":"title","message":"500자까지 쓸 수 있어요."},{"row":2,"name":"body","message":"글이 너무 길어요."},
                 {"row":2,"name":"provider","message":"100자까지 쓸 수 있어요."}]""");
        upload(HEADER + "5,전치사," + (title + "가".repeat(500)).substring(0, 500) + "," + "a".repeat(65_535) + "," + "가".repeat(100) + ",허용")
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @DisplayName("[D02] DB가 같게 보는 제목은 같은 유형에 한 번만 등록한다. 한 파일에 있어도, 먼저 등록했어도 400이다")
    @CsvSource({"time on, TIME ON", "time on, time\u00A0on", "time  on, time on", "time on, ｔｉｍｅ on", "caf\u00E9, cafe\u200B\u0301"})
    void 같은_제목(String first, String second) throws Exception {
        String one = "5,전치사," + title + first + ",본문,제공처,허용\n";
        String other = "5,전치사," + title + second + ",본문,제공처,허용\n";
        assertRejected(HEADER + one + other, "[{\"row\":3,\"name\":\"title\",\"message\":\"파일 안에 같은 유형의 같은 제목이 있어요.\"}]");
        upload(HEADER + one).andExpect(status().isOk());
        count();
        assertRejected(HEADER + other, "[{\"row\":2,\"name\":\"title\",\"message\":\"이미 등록한 개념 자료예요.\"}]");
    }

    @ParameterizedTest
    @DisplayName("[D02] 글자가 달라도 DB가 같게 보는 제목(あ와 ア)은 서버 오류가 아니라 400이다. 한 파일에 있어도, 먼저 등록했어도 같다")
    @CsvSource({"あ, ア", "①, ❶"})
    void DB만_같게_보는_제목(String first, String second) throws Exception {
        String one = "5,전치사," + title + first + ",본문,제공처,허용\n";
        String other = "5,전치사," + title + second + ",본문,제공처,허용\n";
        String fields = "[{\"row\":null,\"name\":\"file\",\"message\":\"이미 등록했거나 파일 안에서 겹치는 값이 있어요.\"}]";
        assertRejected(HEADER + one + other, fields);
        upload(HEADER + one).andExpect(status().isOk());
        count();
        assertRejected(HEADER + other, fields);
    }

    @Test
    @DisplayName("[기획안 6장] 파트마다 그 파트의 유형으로 담는다. 먼저 등록한 제목도 유형이 다르면 쓸 수 있다")
    void 다른_파트와_유형() throws Exception {
        long part6 = rows.type(6);
        String name = rows.strings("SELECT name FROM question_type WHERE id = " + part6).getFirst();
        long part5 = rows.insert("question_type", "part", 5, "name", name, "sort_order", 1);
        upload(HEADER + "5," + name + "," + title + ",본문,제공처,허용\n").andExpect(status().isOk());
        upload(HEADER + "6," + name + "," + title + ",본문,제공처,허용\n").andExpect(status().isOk());
        assertThat(rows.strings("SELECT CONCAT(part, ' ', type_id) FROM lesson WHERE title = '%s' ORDER BY id".formatted(title)))
                .containsExactly("5 " + part5, "6 " + part6);
    }

    @Test
    @DisplayName("[API 1-5] 같은 파일을 다시 올리면 처음 결과를 준다")
    void 같은_파일() throws Exception {
        String csv = HEADER + "5,전치사," + title + ",본문,제공처,허용\n";
        String first = upload(csv).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        upload(csv).andExpect(status().isOk()).andExpect(content().json(first, JsonCompareMode.STRICT));
        assertThat(rows.count("lesson", "TRUE")).isEqualTo(lessonsBefore + 1);
    }

    @Test
    @DisplayName("[API 1-8] 로그인 안 함은 401, 학습자와 운영 관리자는 403이고 저장하지 않는다")
    void 권한() throws Exception {
        String csv = HEADER + "5,전치사," + title + ",본문,제공처,허용\n";
        mvc.perform(multipart("/api/admin/lessons/import").file(file(csv)).with(csrf())).andExpect(status().isUnauthorized());
        upload(csv, "LEARNER").andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        upload(csv, "OPS_ADMIN").andExpect(status().isForbidden());
        assertThat(rows.count("lesson", "TRUE")).isEqualTo(lessonsBefore);
    }

    @Test
    @DisplayName("[docs#172] 틀린 줄의 안내와 로그에 제목과 본문이 없다")
    void 내용을_남기지_않는다(CapturedOutput output) throws Exception {
        assertThat(upload(HEADER + "5,%1$s,%1$s,%1$s,제공처,%1$s".formatted(title)).andExpect(status().isBadRequest()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8)).doesNotContain(title);
        upload(HEADER + "5,전치사,%1$s,%1$s,제공처,허용".formatted(title)).andExpect(status().isOk());
        assertThat(output.getAll()).contains("등록 파일을 거절함", "파일을 등록함").doesNotContain(title);
    }

    private void count() {
        lessonsBefore = rows.count("lesson", "TRUE");
        filesBefore = rows.count("import_file", "TRUE");
    }

    private void assertRejected(String csv, String fields) throws Exception {
        upload(csv).andExpect(status().isBadRequest()).andExpect(content().json("""
                {"code":"INVALID_INPUT","message":"틀린 줄이 있어 하나도 등록하지 않았어요.","fields":%s}""".formatted(fields), JsonCompareMode.STRICT));
        assertThat(rows.count("lesson", "TRUE")).isEqualTo(lessonsBefore);
        assertThat(rows.count("import_file", "TRUE")).isEqualTo(filesBefore);
    }

    private ResultActions upload(String csv) throws Exception {
        return upload(csv, "CONTENT_ADMIN");
    }

    private ResultActions upload(String csv, String role) throws Exception {
        return mvc.perform(multipart("/api/admin/lessons/import").file(file(csv)).with(csrf())
                .with(authentication(UsernamePasswordAuthenticationToken.authenticated(12L, null, AuthorityUtils.createAuthorityList("ROLE_" + role)))));
    }

    private static MockMultipartFile file(String csv) {
        return new MockMultipartFile("file", "fake.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
    }
}
