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

/** 단어와 예문은 모두 지어낸 것이다 (D-010). 파일 전체의 오류와 동시 등록은 문제와 같은 코드라 QuestionImportDbTest에서 본다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class WordImportDbTest {

    static final String HEADER = "word,meaning,example,example_meaning,level,provider,permission_status\n";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    TestRows rows;
    String word;
    int wordsBefore;
    int filesBefore;

    @BeforeEach
    void setUp() {
        rows = new TestRows(jdbc);
        word = "Fake" + UUID.randomUUID();
        count();
    }

    @Test
    @DisplayName("[API 8-4] 등록하면 파일의 순서대로 바로 공개되고, 뜻과 예문은 순번 1에 담긴다. 난이도와 예문은 없어도 된다")
    void 등록한다() throws Exception {
        upload(HEADER + word + ",가짜 뜻,\"Made up, example.\",가짜 예문의 뜻,2,가짜 제공처,허용\n" + word + "-2,가짜 뜻,,,,가짜 제공처,허용\n")
                .andExpect(status().isOk()).andExpect(jsonPath("$.fileName").value("fake.csv")).andExpect(jsonPath("$.importedCount").value(2));

        assertThat(rows.strings("""
                SELECT CONCAT_WS(' | ', SUBSTRING(w.word, 41), IFNULL(w.difficulty, '없음'), w.provider, w.permission_status, w.status, m.seq, m.meaning,
                       IFNULL(m.example, '없음'), IFNULL(m.example_meaning, '없음'), f.kind, f.uploaded_by)
                FROM word w JOIN word_meaning m ON m.word_id = w.id JOIN import_file f ON f.id = w.import_file_id
                WHERE w.word LIKE '%s%%' ORDER BY w.id""".formatted(word))).containsExactly(
                " | 2 | 가짜 제공처 | ALLOWED | PUBLISHED | 1 | 가짜 뜻 | Made up, example. | 가짜 예문의 뜻 | WORD | 12",
                "-2 | 없음 | 가짜 제공처 | ALLOWED | PUBLISHED | 1 | 가짜 뜻 | 없음 | 없음 | WORD | 12");
    }

    @ParameterizedTest(name = "{0} → {1}")
    @DisplayName("[D02] 마지막 줄만 틀려도 0건이고, 틀린 칸의 이름과 까닭을 알린다")
    @CsvSource(delimiter = '|', textBlock = """
            ,뜻,,,,제공처,허용                     | word              | 꼭 필요한 값이에요.
            new,,,,,제공처,허용                    | meaning           | 꼭 필요한 값이에요.
            new,뜻,,예문의 뜻,,제공처,허용         | example           | 예문의 뜻을 적었으면 예문도 적어 주세요.
            new,뜻,,,6,제공처,허용                 | level             | 난이도는 1~5 가운데 하나여야 해요.
            new,뜻,,,,,허용                        | provider          | 꼭 필요한 값이에요.
            new,뜻,,,,제공처,확인 전               | permission_status | 사용 허락을 받은 자료만 등록할 수 있어요.
            new,뜻,,,,제공처,중지                  | permission_status | 사용 허락을 받은 자료만 등록할 수 있어요.
            """)
    void 틀린_칸(String line, String column, String message) throws Exception {
        assertRejected(HEADER + word + ",뜻,,,,제공처,허용\n" + line, "[{\"row\":3,\"name\":\"%s\",\"message\":\"%s\"}]".formatted(column, message));
    }

    @Test
    @DisplayName("[DB설계] 글자 수는 단어 100자, 뜻 500자까지다")
    void 글자_수() throws Exception {
        assertRejected(HEADER + "a".repeat(101) + "," + "가".repeat(501) + ",,,,제공처,허용", """
                [{"row":2,"name":"word","message":"100자까지 쓸 수 있어요."},{"row":2,"name":"meaning","message":"500자까지 쓸 수 있어요."}]""");
        String tooLong = "a".repeat(65_536);
        assertRejected(HEADER + word + ",뜻," + tooLong + "," + tooLong + ",," + "가".repeat(101) + ",허용", """
                [{"row":2,"name":"example","message":"글이 너무 길어요."},{"row":2,"name":"example_meaning","message":"글이 너무 길어요."},
                 {"row":2,"name":"provider","message":"100자까지 쓸 수 있어요."}]""");
        upload(HEADER + (word + "a".repeat(100)).substring(0, 100) + "," + "가".repeat(500) + ",,,,제공처,허용").andExpect(status().isOk());
    }

    @Test
    @DisplayName("[D02] 같은 단어는 덮어쓰지 않고 알린다. 대소문자가 다르면 다른 단어다")
    void 같은_단어() throws Exception {
        String line = ",뜻,,,,제공처,허용\n";
        upload(HEADER + word + line + word.toLowerCase() + line).andExpect(status().isOk());
        count();
        assertRejected(HEADER + word + "\u200B" + line + word + "-2" + line + word + "-2\u00AD" + line, """
                [{"row":2,"name":"word","message":"이미 등록한 단어예요."},{"row":4,"name":"word","message":"파일 안에 같은 단어가 있어요."}]""");
    }

    @ParameterizedTest(name = "{0} = {1}")
    @DisplayName("[D02] 화면에서 똑같이 보이는 단어는 같은 단어다. 한 파일에 있어도, 먼저 등록했어도 400이다")
    @CsvSource({"ice cream, ice\u00A0cream", "ice\u2002cream, ice\u2003cream", "ice  cream, ice cream", "caf\u00E9, cafe\u0301", "icecream, ice\u034Fcream",
            "caf\u00E9, cafe\u200B\u0301", "ice cream, ice \u200B cream"})
    void 똑같이_보이는_단어(String first, String second) throws Exception {
        String line = ",뜻,,,,제공처,허용\n";
        String one = word + first;
        String other = word + second;
        assertRejected(HEADER + one + line + other + line, """
                [{"row":3,"name":"word","message":"파일 안에 같은 단어가 있어요."}]""");
        upload(HEADER + one + line).andExpect(status().isOk());
        count();
        assertRejected(HEADER + other + line, """
                [{"row":2,"name":"word","message":"이미 등록한 단어예요."}]""");
    }

    @Test
    @DisplayName("[API 1-5] 같은 파일을 다시 올리면 처음 결과를 준다")
    void 같은_파일() throws Exception {
        String csv = HEADER + word + ",뜻,,,,제공처,허용\n";
        String first = upload(csv).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        upload(csv).andExpect(status().isOk()).andExpect(content().json(first, JsonCompareMode.STRICT));
        assertThat(rows.count("word", "TRUE")).isEqualTo(wordsBefore + 1);
    }

    @Test
    @DisplayName("[API 1-8] 로그인 안 함은 401, 학습자와 운영 관리자는 403이고 저장하지 않는다")
    void 권한() throws Exception {
        String csv = HEADER + word + ",뜻,,,,제공처,허용\n";
        mvc.perform(multipart("/api/admin/words/import").file(file(csv)).with(csrf())).andExpect(status().isUnauthorized());
        upload(csv, "LEARNER").andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        upload(csv, "OPS_ADMIN").andExpect(status().isForbidden());
        assertThat(rows.count("word", "TRUE")).isEqualTo(wordsBefore);
        upload(csv).andExpect(status().isOk());
    }

    @Test
    @DisplayName("[docs#172] 틀린 줄의 안내와 로그에 단어, 뜻, 예문이 없다")
    void 내용을_남기지_않는다(CapturedOutput output) throws Exception {
        String line = "%1$s,%1$s,%1$s,%1$s,".formatted(word);
        assertThat(upload(HEADER + line + "9,제공처," + word).andExpect(status().isBadRequest()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8)).doesNotContain(word);
        upload(HEADER + line + "1,제공처,허용").andExpect(status().isOk());
        assertThat(output.getAll()).contains("등록 파일을 거절함", "파일을 등록함").doesNotContain(word);
    }

    private void count() {
        wordsBefore = rows.count("word", "TRUE");
        filesBefore = rows.count("import_file", "TRUE");
    }

    private void assertRejected(String csv, String fields) throws Exception {
        upload(csv).andExpect(status().isBadRequest()).andExpect(content().json("""
                {"code":"INVALID_INPUT","message":"틀린 줄이 있어 하나도 등록하지 않았어요.","fields":%s}""".formatted(fields), JsonCompareMode.STRICT));
        assertThat(rows.count("word", "TRUE")).isEqualTo(wordsBefore);
        assertThat(rows.count("import_file", "TRUE")).isEqualTo(filesBefore);
    }

    private ResultActions upload(String csv) throws Exception {
        return upload(csv, "CONTENT_ADMIN");
    }

    private ResultActions upload(String csv, String role) throws Exception {
        return mvc.perform(multipart("/api/admin/words/import").file(file(csv)).with(csrf())
                .with(authentication(UsernamePasswordAuthenticationToken.authenticated(12L, null, AuthorityUtils.createAuthorityList("ROLE_" + role)))));
    }

    private static MockMultipartFile file(String csv) {
        return new MockMultipartFile("file", "fake.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
    }
}
