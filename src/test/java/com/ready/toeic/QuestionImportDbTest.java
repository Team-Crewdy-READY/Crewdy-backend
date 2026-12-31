package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ready.toeic.content.application.service.ImportResult;
import com.ready.toeic.content.application.service.ImportService;
import com.ready.toeic.content.application.usecase.GradingKey;
import com.ready.toeic.content.application.usecase.QuestionUseCase;
import com.ready.toeic.global.error.BaseException;
import com.ready.toeic.global.error.ErrorBody;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mockito;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** 문제는 모두 지어낸 것이다 (D-010). */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class QuestionImportDbTest {

    static final Instant NOW = Instant.parse("2027-01-13T01:20:00.123456Z");
    static final List<String> COLUMNS = List.of("code", "part", "group_code", "type", "sentence", "choice_a", "choice_b", "choice_c",
            "choice_d", "answer", "explanation", "reason_a", "reason_b", "reason_c", "reason_d", "provider", "permission_status",
            "translation", "level", "trap_a", "trap_b", "trap_c", "trap_d");
    static final String HEADER = String.join(",", COLUMNS) + "\n";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ImportService imports;

    @Autowired
    QuestionUseCase questions;

    @MockitoBean
    Clock clock;

    TestRows rows;
    String code;
    int questionsBefore;
    int filesBefore;

    @BeforeEach
    void setUp() {
        Mockito.when(clock.instant()).thenReturn(NOW);
        Mockito.when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        rows = new TestRows(jdbc);
        code = "FAKE-" + TestRows.unique();
        questionsBefore = rows.count("question", "TRUE");
        filesBefore = rows.count("import_file", "TRUE");
    }

    @Test
    @DisplayName("[API 8-4] 등록하면 바로 공개되고, 쉼표·줄바꿈·수식·HTML을 글자 그대로 저장한다")
    void 등록한다() throws Exception {
        String csv = "\uFEFF" + HEADER + line("sentence", "\"=1+1, <b>made</b>\n\"\"up\"\" -------.\"", "trap_b", "POS_ADV_ADJ",
                "translation", "가짜 해석", "level", "5") + "\n,,\n" + line("code", code + "-2", "level", "");
        upload(csv).andExpect(status().isOk()).andExpect(content().json("""
                {"fileName":"fake.csv","importedCount":2,"importedAt":"2027-01-13T10:20:00+09:00"}""", JsonCompareMode.STRICT));

        assertThat(jdbc.queryForMap("""
                SELECT q.body, q.difficulty, q.translation, q.source, q.provider, q.permission_status, q.status, q.version, t.name,
                       f.uploaded_by, f.row_count FROM question q JOIN question_type t ON t.id = q.type_id
                JOIN import_file f ON f.id = q.import_file_id WHERE q.question_no = ?""", code))
                .containsEntry("body", "=1+1, <b>made</b>\n\"up\" -------.").containsEntry("difficulty", 5)
                .containsEntry("translation", "가짜 해석").containsEntry("source", "PARTNER").containsEntry("provider", "가짜 제공처")
                .containsEntry("permission_status", "ALLOWED").containsEntry("status", "PUBLISHED").containsEntry("version", 0)
                .containsEntry("name", "품사").containsEntry("uploaded_by", 12L).containsEntry("row_count", 2);
        long second = id(code + "-2");
        assertThat(jdbc.queryForObject("SELECT difficulty FROM question WHERE id = ?", Integer.class, second)).as("난이도가 없으면 3").isEqualTo(3);
        assertThat(questions.getGradingKeys(List.of(id(code))).getFirst().choices()).containsExactly(
                new GradingKey.Choice("A", null, "UNKNOWN", GradingKey.Cause.UNKNOWN),
                new GradingKey.Choice("B", "가짜 이유 B", "POS_ADV_ADJ", GradingKey.Cause.GRAMMAR),
                new GradingKey.Choice("C", "가짜 이유 C", "UNKNOWN", GradingKey.Cause.UNKNOWN),
                new GradingKey.Choice("D", "가짜 이유 D", "UNKNOWN", GradingKey.Cause.UNKNOWN));
    }

    @ParameterizedTest(name = "{0}={1}")
    @DisplayName("[D02] 틀린 칸의 이름과 까닭을 알린다")
    @CsvSource(nullValues = "없음", textBlock = """
            code,              '',        꼭 필요한 값이에요.
            part,              6,         문제 파일은 Part 5만 등록할 수 있어요.
            group_code,        G1,        Part 5는 묶음 번호를 비워 주세요.
            type,              없는유형,  유형 목록에 없는 이름이에요.
            sentence,          ' ',       꼭 필요한 값이에요.
            choice_d,          '',        꼭 필요한 값이에요.
            answer,            E,         정답은 A~D 가운데 하나여야 해요.
            explanation,       '',        꼭 필요한 값이에요.
            reason_a,          가짜,      정답 보기의 이유는 비워 주세요.
            reason_b,          '',        꼭 필요한 값이에요.
            provider,          '',        꼭 필요한 값이에요.
            provider,          '\u00A0\u200B', 꼭 필요한 값이에요.
            permission_status, 확인 전,   사용 허락을 받은 자료만 등록할 수 있어요.
            permission_status, 중지,      사용 허락을 받은 자료만 등록할 수 있어요.
            permission_status, ALLOWED,   '허락 상태는 확인 전, 허용, 중지 가운데 하나여야 해요.'
            level,             0,         난이도는 1~5 가운데 하나여야 해요.
            level,             6,         난이도는 1~5 가운데 하나여야 해요.
            trap_b,            MADE_UP,   보기를 고르는 이유의 목록에 없는 값이에요.
            trap_a,            POS_VERB,  정답 보기에는 고르는 이유를 적지 않아요.
            """)
    void 틀린_칸(String column, String value, String message) throws Exception {
        assertRejected(HEADER + line(column, value), """
                [{"row":2,"name":"%s","message":"%s"}]""".formatted(column, message));
    }

    @Test
    @DisplayName("[docs#172] 마지막 줄만 틀려도 0건이고, 여러 줄이 틀리면 모두 알린다. 빈 줄과 줄바꿈이 있어도 줄 번호가 맞다")
    void 한_줄이라도_틀리면() throws Exception {
        assertRejected(HEADER + line("sentence", "\"made\nup\"") + line("code", code + "-2") + "\n" + line("code", code + "-3", "answer", "E"),
                "[{\"row\":5,\"name\":\"answer\",\"message\":\"정답은 A~D 가운데 하나여야 해요.\"}]");
        assertRejected(HEADER + line("answer", "", "level", "9") + line("code", code + "-2") + "a,b\n" + line("code", code.toLowerCase()), """
                [{"row":2,"name":"level","message":"난이도는 1~5 가운데 하나여야 해요."},
                 {"row":2,"name":"answer","message":"꼭 필요한 값이에요."},
                 {"row":4,"name":"file","message":"칸의 수가 제목 줄과 달라요."},
                 {"row":5,"name":"code","message":"파일 안에 같은 문제 번호가 있어요."}]""");
    }

    @Test
    @DisplayName("[D02] 이미 있는 문제 번호는 대소문자가 달라도 덮어쓰지 않고 알린다")
    void 이미_있는_번호() throws Exception {
        upload(HEADER + line()).andExpect(status().isOk());
        questionsBefore++;
        filesBefore++;
        assertRejected(HEADER + line("code", code + "-2") + line("code", code.toLowerCase(), "sentence", "다른 가짜 문장"),
                "[{\"row\":3,\"name\":\"code\",\"message\":\"이미 등록한 문제 번호예요.\"}]");
    }

    @Test
    @DisplayName("[docs#172] 보이지 않는 글자만 다른 번호도 같은 번호로 보고 500이 아니라 틀린 줄로 알린다")
    void 보이지_않는_글자() throws Exception {
        assertRejected(HEADER + line() + line("code", code + "\u200B"),
                "[{\"row\":3,\"name\":\"code\",\"message\":\"파일 안에 같은 문제 번호가 있어요.\"}]");
        upload(HEADER + line()).andExpect(status().isOk());
        questionsBefore++;
        filesBefore++;
        assertRejected(HEADER + line("code", "\uFE0F" + code + "\u00AD"),
                "[{\"row\":2,\"name\":\"code\",\"message\":\"이미 등록한 문제 번호예요.\"}]");
    }

    @Test
    @DisplayName("[개발규칙 1-6] 다른 파일에 같은 번호가 동시에 오면 하나만 저장되고 나머지는 틀린 줄로 알린다")
    void 동시에_같은_번호() throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        AtomicInteger rejected = new AtomicInteger();
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (Future<?> result : List.of("가짜 문장 1", "가짜 문장 2").stream().map(sentence -> pool.submit(() -> {
                start.await();
                try {
                    imports.importQuestions("fake.csv", (HEADER + line("sentence", sentence)).getBytes(StandardCharsets.UTF_8), 12);
                } catch (BaseException e) {
                    assertThat(e.fields()).extracting(ErrorBody.Field::message).containsExactly("이미 등록한 문제 번호예요.");
                    rejected.incrementAndGet();
                }
                return null;
            })).toList()) {
                result.get();
            }
        }
        assertThat(rejected).hasValue(1);
        assertThat(rows.count("question", "TRUE")).isEqualTo(questionsBefore + 1);
        assertThat(rows.count("import_file", "TRUE")).isEqualTo(filesBefore + 1);
    }

    @Test
    @DisplayName("[API 1-6] 파일이 없거나 multipart의 형식이 깨졌으면 500이 아니라 400이다")
    void 파일이_없음() throws Exception {
        mvc.perform(multipart("/api/admin/questions/import").with(csrf()).with(contentAdmin())).andExpect(status().isBadRequest())
                .andExpect(content().json("""
                        {"code":"INVALID_INPUT","message":"입력한 내용을 확인해 주세요.",
                         "fields":[{"name":"file","message":"꼭 필요한 값이에요."}]}""", JsonCompareMode.STRICT));
        mvc.perform(post("/api/admin/questions/import").contentType("multipart/form-data").content("broken").with(csrf()).with(contentAdmin()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("[API 1-7] 파일 전체가 틀리면 row는 null이고 name은 file이다")
    void 파일이_틀림() throws Exception {
        assertFileRejected((HEADER + line()).getBytes(Charset.forName("MS949")), "UTF-8로 저장한 CSV 파일이 아니에요.");
        assertFileRejected(new byte[0], "등록할 줄이 없어요.");
        assertFileRejected(HEADER, "등록할 줄이 없어요.");
        assertFileRejected(HEADER.replace(",answer", "") + line(), "제목 줄에 빠진 칸이 있어요: answer");
        assertFileRejected(HEADER.replace("trap_b", "trap_x") + line(), "제목 줄에 모르는 칸이나 두 번 적은 칸이 있어요.");
        assertFileRejected(HEADER.replace("trap_b", "trap_a") + line(), "제목 줄에 모르는 칸이나 두 번 적은 칸이 있어요.");
        assertFileRejected(HEADER + "\"닫지 않은 따옴표", "CSV의 형식이 맞지 않아요. 큰따옴표를 확인해 주세요.");
    }

    @Test
    @DisplayName("[API 1-7] 1,000줄은 등록하고 1,001줄은 거절한다")
    void 줄_수() throws Exception {
        assertFileRejected(HEADER + lines(1001), "한 파일에 1,000줄까지 올릴 수 있어요. 파일을 나눠 주세요.");
        upload(HEADER + lines(1000)).andExpect(status().isOk());
        assertThat(rows.count("question", "TRUE")).isEqualTo(questionsBefore + 1000);
    }

    @Test
    @DisplayName("[기획안 6장] 글자 수는 DB의 칸에 들어가는 만큼만 받는다")
    void 글자_수() throws Exception {
        upload(HEADER + line("choice_b", "😀".repeat(500), "explanation", "가".repeat(21_845))).andExpect(status().isOk());
        questionsBefore++;
        filesBefore++;
        code += "-2";
        assertRejected(HEADER + line("choice_b", "가".repeat(501), "explanation", "가".repeat(21_846)), """
                [{"row":2,"name":"explanation","message":"글이 너무 길어요."},{"row":2,"name":"choice_b","message":"500자까지 쓸 수 있어요."}]""");
    }

    @Test
    @DisplayName("[API 1-5] 같은 파일을 다시 올리면 이름이 달라도 처음 결과를 주고 더 저장하지 않는다")
    void 같은_파일() throws Exception {
        String csv = HEADER + line();
        String first = upload(csv).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Mockito.when(clock.instant()).thenReturn(NOW.plusSeconds(3600));
        upload(new MockMultipartFile("file", "other.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)), "CONTENT_ADMIN")
                .andExpect(status().isOk()).andExpect(content().json(first, JsonCompareMode.STRICT));
        assertThat(rows.count("question", "TRUE")).isEqualTo(questionsBefore + 1);
    }

    @Test
    @DisplayName("[개발규칙 1-6] 같은 파일을 동시에 2번 올려도 한 번만 저장되고 둘 다 처음 결과를 받는다")
    void 동시에_같은_파일() throws Exception {
        byte[] csv = (HEADER + lines(50)).getBytes(StandardCharsets.UTF_8);
        CyclicBarrier start = new CyclicBarrier(2);
        Callable<ImportResult> work = () -> {
            start.await();
            return imports.importQuestions("fake.csv", csv, 12);
        };
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<ImportResult>> results = pool.invokeAll(List.of(work, work));
            assertThat(results.get(0).get()).isEqualTo(results.get(1).get());
        }
        assertThat(rows.count("question", "TRUE")).isEqualTo(questionsBefore + 50);
        assertThat(rows.count("import_file", "TRUE")).isEqualTo(filesBefore + 1);
    }

    @Test
    @DisplayName("[API 1-8] 로그인 안 함은 401, 학습자와 운영 관리자는 403이고 저장하지 않는다")
    void 권한() throws Exception {
        MockMultipartFile file = file((HEADER + line()).getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/admin/questions/import").file(file).with(csrf())).andExpect(status().isUnauthorized());
        upload(file, "LEARNER").andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        upload(file, "OPS_ADMIN").andExpect(status().isForbidden());
        assertThat(rows.count("question", "TRUE")).isEqualTo(questionsBefore);
        upload(file, "CONTENT_ADMIN").andExpect(status().isOk());
    }

    @Test
    @DisplayName("[docs#172] 틀린 줄의 안내와 로그에 문제 본문, 정답, 해설이 없다")
    void 본문을_남기지_않는다(CapturedOutput output) throws Exception {
        String secret = "비밀문장" + TestRows.unique();
        // 제목 줄이 없어 첫 문제가 제목 자리에 온 파일도 본다
        for (String csv : List.of(HEADER + line("sentence", secret, "type", secret, "answer", secret, "level", secret, "trap_b", secret,
                "permission_status", secret, "part", secret), line("sentence", secret))) {
            assertThat(upload(csv).andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8))
                    .doesNotContain(secret);
        }
        upload(HEADER + line("sentence", secret, "explanation", secret)).andExpect(status().isOk());
        assertThat(output.getAll()).contains("등록 파일을 거절함", "파일을 등록함").doesNotContain(secret);
    }

    private void assertRejected(String csv, String fields) throws Exception {
        assertRejected(csv.getBytes(StandardCharsets.UTF_8), fields);
    }

    private void assertFileRejected(String csv, String message) throws Exception {
        assertFileRejected(csv.getBytes(StandardCharsets.UTF_8), message);
    }

    private void assertFileRejected(byte[] csv, String message) throws Exception {
        assertRejected(csv, "[{\"row\":null,\"name\":\"file\",\"message\":\"%s\"}]".formatted(message));
    }

    private void assertRejected(byte[] csv, String fields) throws Exception {
        upload(file(csv), "CONTENT_ADMIN").andExpect(status().isBadRequest()).andExpect(content().json("""
                {"code":"INVALID_INPUT","message":"틀린 줄이 있어 하나도 등록하지 않았어요.","fields":%s}""".formatted(fields), JsonCompareMode.STRICT));
        assertThat(rows.count("question", "TRUE")).isEqualTo(questionsBefore);
        assertThat(rows.count("import_file", "TRUE")).as("실패한 파일은 남기지 않아 고쳐서 다시 올릴 수 있다").isEqualTo(filesBefore);
    }

    private ResultActions upload(String csv) throws Exception {
        return upload(file(csv.getBytes(StandardCharsets.UTF_8)), "CONTENT_ADMIN");
    }

    private ResultActions upload(MockMultipartFile file, String role) throws Exception {
        return mvc.perform(multipart("/api/admin/questions/import").file(file).with(csrf()).with(role(role)));
    }

    private static RequestPostProcessor contentAdmin() {
        return role("CONTENT_ADMIN");
    }

    private static RequestPostProcessor role(String role) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(12L, null, AuthorityUtils.createAuthorityList("ROLE_" + role)));
    }

    private static MockMultipartFile file(byte[] content) {
        return new MockMultipartFile("file", "fake.csv", "text/csv", content);
    }

    private long id(String questionNo) {
        return jdbc.queryForObject("SELECT id FROM question WHERE question_no = ?", Long.class, questionNo);
    }

    private String lines(int count) {
        return IntStream.range(0, count).mapToObj(i -> line("code", code + "-" + i)).collect(Collectors.joining());
    }

    /** 맞는 줄 하나. 칸 이름과 값을 번갈아 받아 그 칸만 바꾼다 */
    private String line(String... changes) {
        List<String> values = new ArrayList<>(List.of(code, "5", "", "품사", "Made up ------- sentence.", "가짜 A", "가짜 B",
                "가짜 C", "가짜 D", "A", "가짜 해설", "", "가짜 이유 B", "가짜 이유 C", "가짜 이유 D", "가짜 제공처", "허용", "", "", "", "", "", ""));
        for (int i = 0; i < changes.length; i += 2) {
            values.set(COLUMNS.indexOf(changes[i]), changes[i + 1]);
        }
        return String.join(",", values) + "\n";
    }
}
