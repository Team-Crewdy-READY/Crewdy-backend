package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ready.toeic.account.application.service.PasswordHasher;
import com.ready.toeic.account.application.usecase.StudyProfile;
import com.ready.toeic.account.application.usecase.StudyProfileUseCase;
import com.ready.toeic.account.presentation.dto.LoginRequest;
import com.ready.toeic.global.error.BaseException;
import com.ready.toeic.global.error.CommonErrorCode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/** 로그인, 내 정보, 목표, AI 분석 동의를 실제 DB로 본다. 쿠키와 세션은 LoginSessionDbTest에 있다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class AccountApiDbTest {

    /** KST로 2027-01-13 23:59:59 */
    static final Instant NOW = Instant.parse("2027-01-13T14:59:59Z");
    static final String PASSWORD = "made up 비밀번호";
    static final String LOGIN_FAILED = "{\"code\":\"LOGIN_FAILED\",\"message\":\"이메일이나 비밀번호가 맞지 않아요.\",\"fields\":[]}";
    static final String TOO_MANY = "{\"code\":\"TOO_MANY_ATTEMPTS\",\"message\":\"잠시 뒤에 다시 시도해 주세요.\",\"fields\":[]}";

    static final AtomicInteger LAST_IP = new AtomicInteger();

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PasswordHasher passwords;

    @Autowired
    StudyProfileUseCase profiles;

    @Autowired
    TransactionTemplate transaction;

    @MockitoBean
    Clock clock;

    TestRows rows;
    String email;
    String ip;
    long id;

    @BeforeEach
    void setUp() {
        at(NOW);
        ip = nextIp();
        rows = new TestRows(jdbc);
        email = TestRows.unique() + "@example.com";
        id = rows.account(email, passwords.hash(PASSWORD), "LEARNER");
    }

    // 로그인

    @Test
    @DisplayName("[D-097] 앞뒤 공백과 대소문자가 달라도 로그인되고 응답은 GET /api/me와 같다")
    void 로그인한다() throws Exception {
        login("  " + email.toUpperCase() + " ", PASSWORD).andExpect(status().isOk()).andExpect(content().json("""
                {"accountId":%d,"name":"김토익","role":"LEARNER","aiConsent":false,"goal":null,"today":"2027-01-13","demo":false}"""
                .formatted(id), JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("[D-098] 있는 이메일과 없는 이메일의 1~4번째는 401, 5번째부터 429이고 상태와 본문이 같다. 막힌 동안에는 맞아도 429다")
    void 틀리면_막는다(CapturedOutput output) throws Exception {
        for (String who : List.of(email, "nobody-" + email)) {
            for (int i = 1; i <= 4; i++) {
                login(who, "wrong-secret").andExpect(status().isUnauthorized()).andExpect(content().json(LOGIN_FAILED, JsonCompareMode.STRICT));
            }
            login(who, "wrong-secret").andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "60"))
                    .andExpect(content().json(TOO_MANY, JsonCompareMode.STRICT));
            at(NOW.plusSeconds(59));
            login(who, PASSWORD).andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "1"));
            at(NOW);
        }
        at(NOW.plusSeconds(60));
        login(email, PASSWORD).andExpect(status().isOk());
        assertThat(output).doesNotContain("wrong-secret", PASSWORD, email);
    }

    @Test
    @DisplayName("[D-097] 대소문자와 공백을 바꿔 가며 틀려도 한 이메일로 센다")
    void 같은_이메일로_센다() throws Exception {
        for (String who : List.of(email, email.toUpperCase(), " " + email, email + " ")) {
            login(who, "wrong").andExpect(status().isUnauthorized());
        }
        login(email.toUpperCase(), "wrong").andExpect(status().isTooManyRequests());
    }

    @Test
    @DisplayName("[D-098] 5번째가 맞으면 로그인되고 다시 처음부터 센다")
    void 다섯_번째가_맞으면_로그인된다() throws Exception {
        for (int round = 0; round < 2; round++) {
            for (int i = 1; i <= 4; i++) {
                login(email, "wrong").andExpect(status().isUnauthorized());
            }
            login(email, PASSWORD).andExpect(status().isOk());
        }
    }

    @Test
    @DisplayName("[D-093] 비밀번호가 없는 계정도 틀린 비밀번호와 응답이 같다")
    void 비밀번호가_없는_계정() throws Exception {
        String social = TestRows.unique() + "@example.com";
        rows.account(social, null, "LEARNER");
        login(social, PASSWORD).andExpect(status().isUnauthorized()).andExpect(content().json(LOGIN_FAILED, JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("[D-098] DB가 같게 보는 전각 글자로 바꿔도 실패 횟수를 피해 로그인할 수 없다")
    void 글자를_바꿔_피할_수_없다() throws Exception {
        String wide = email.replace("example", "ｅxample");
        assertThat(rows.count("account", "email = ?", wide)).isEqualTo(1);
        login(wide, PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("[API 1-6] 이메일이나 비밀번호가 비면 400이고 실패로 세지 않는다")
    void 빈_값은_400이다() throws Exception {
        for (int i = 0; i < 6; i++) {
            login(" ", "").andExpect(status().isBadRequest()).andExpect(content().json("""
                    {"code":"INVALID_INPUT","message":"입력한 내용을 확인해 주세요.","fields":[
                     {"name":"email","message":"이메일을 넣어 주세요."},{"name":"password","message":"비밀번호를 넣어 주세요."}]}"""));
            login(email, "").andExpect(status().isBadRequest());
        }
        login(email, PASSWORD).andExpect(status().isOk());
    }

    @ParameterizedTest
    @DisplayName("[API 1-6] 너무 길거나 쓸 수 없는 글자가 있거나 글자가 아닌 값은 400이다")
    @CsvSource(delimiter = '|', textBlock = """
            {"email":"a@example.com","password":"\\ud800"}         | password
            {"email":"\\ud800@example.com","password":"made-up"}  | email
            {"email":1,"password":"made-up"}                      | email
            {"email":"a@example.com","password":true}             | password
            {"email":"a@example.com","password":1.5}              | password
            """)
    void 틀린_로그인_값(String body, String field) throws Exception {
        loginBody(body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fields.length()").value(1)).andExpect(jsonPath("$.fields[0].name").value(field));
    }

    @Test
    @DisplayName("[docs#171] 이메일은 254자, 비밀번호는 128자까지 받는다. 짝이 맞는 이모지는 쓸 수 있다")
    void 길이의_끝() throws Exception {
        String longest = "a".repeat(242) + "@example.com";
        login(longest, "😀".repeat(64)).andExpect(status().isUnauthorized());
        login("a" + longest, "made-up").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields[0].name").value("email"));
        login(email, "a".repeat(129)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields[0].name").value("password"));
    }

    @Test
    @DisplayName("[개발규칙 5장] 로그인 요청을 글자로 바꿔도 이메일과 비밀번호가 없다")
    void 요청에_비밀값이_없다() {
        assertThat(new LoginRequest(email, PASSWORD).toString()).doesNotContain(email, PASSWORD);
    }

    @Test
    @DisplayName("[개발규칙 5장] 한 IP의 101번째 로그인은 이메일이 달라도 맞아도 429이고, 다른 IP는 로그인된다")
    void 한_IP는_100번까지다() throws Exception {
        for (int i = 1; i <= 100; i++) {   // 5번째부터는 막혀서 비밀번호를 계산하지 않는다
            login("nobody-" + email, "wrong");
            at(NOW.plusSeconds(60));   // 첫 번째만 일찍 보낸다. 기다릴 시간은 가장 오래된 것으로 정한다
        }
        at(NOW.plusSeconds(90));
        login(email, PASSWORD).andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "510"))
                .andExpect(content().json(TOO_MANY, JsonCompareMode.STRICT));
        ip = nextIp();
        login(email, PASSWORD).andExpect(status().isOk());
    }

    @Test
    @DisplayName("[D-099] 내 정보를 보거나 로그인에 실패한 것은 쓴 날로 적지 않는다")
    void 보기만_하면_적지_않는다() throws Exception {
        jdbc.update("UPDATE account SET last_active_on = '2026-01-13', deletion_notified_at = ? WHERE id = ?", TestRows.AT, id);
        mvc.perform(get("/api/me").with(as("LEARNER"))).andExpect(status().isOk());
        login(email, "wrong").andExpect(status().isUnauthorized());
        assertThat(rows.count("account", "id = ? AND last_active_on = '2026-01-13' AND deletion_notified_at = ?", id, TestRows.AT)).isEqualTo(1);
    }

    @Test
    @DisplayName("[D-086] 쓴 날이 비어 있는 계정도 로그인하면 적는다")
    void 처음_쓴_날을_적는다() throws Exception {
        assertThat(rows.count("account", "id = ? AND last_active_on IS NULL", id)).isEqualTo(1);
        login(email, PASSWORD).andExpect(status().isOk());
        assertThat(rows.count("account", "id = ? AND last_active_on = '2027-01-13'", id)).isEqualTo(1);
    }

    @Test
    @DisplayName("[D-086] 로그인하면 마지막으로 쓴 날을 KST로 적고 삭제를 알린 시각을 비운다")
    void 쓴_날을_적는다() throws Exception {
        jdbc.update("UPDATE account SET last_active_on = '2026-01-13', deletion_notified_at = ? WHERE id = ?", TestRows.AT, id);
        at(NOW.plusSeconds(1));
        login(email, PASSWORD).andExpect(jsonPath("$.today").value("2027-01-14"));
        assertThat(rows.count("account", "id = ? AND last_active_on = '2027-01-14' AND deletion_notified_at IS NULL", id)).isEqualTo(1);
    }

    // 목표

    @Test
    @DisplayName("[API 2장] 보낸 칸만 바꾸고 null이면 비운다. {}를 보내면 건너뛴 것으로 남는다")
    void 보낸_칸만_바꾼다() throws Exception {
        goal("{}").andExpect(status().isOk()).andExpect(goalIs("null", "null", "null"));
        goal("{\"targetScore\":700,\"examDate\":\"2027-02-28\"}").andExpect(goalIs("700", "\"2027-02-28\"", "null"));
        goal("{\"dailyCount\":20}").andExpect(goalIs("700", "\"2027-02-28\"", "20"));
        goal("{\"examDate\":null}").andExpect(goalIs("700", "null", "20"));
        mvc.perform(get("/api/me").with(as("LEARNER"))).andExpect(goalIs("700", "null", "20"));
        goal("{\"targetScore\":null,\"dailyCount\":null}").andExpect(goalIs("null", "null", "null"));
        assertThat(rows.count("learning_goal", "account_id = ?", id)).isEqualTo(1);
    }

    private static ResultMatcher goalIs(String score, String date, String count) {
        return content().json("{\"goal\":{\"targetScore\":%s,\"examDate\":%s,\"dailyCount\":%s}}".formatted(score, date, count));
    }

    @ParameterizedTest
    @DisplayName("[API 2장] 경계의 값은 저장된다. 시험일은 오늘(KST)부터다")
    @ValueSource(strings = {"{\"targetScore\":10}", "{\"targetScore\":990}", "{\"examDate\":\"2027-01-13\"}", "{\"examDate\":\"9999-12-31\"}",
            "{\"dailyCount\":10}", "{\"dailyCount\":30}"})
    void 맞는_목표(String body) throws Exception {
        goal(body).andExpect(status().isOk());
    }

    @ParameterizedTest
    @DisplayName("[API 2장] 범위를 벗어난 값은 그 칸을 알리고 하나도 저장하지 않는다")
    @CsvSource(delimiter = '|', textBlock = """
            {"targetScore":5}             | targetScore
            {"targetScore":995}           | targetScore
            {"targetScore":702}           | targetScore
            {"targetScore":"높게"}        | targetScore
            {"targetScore":700.9}         | targetScore
            {"targetScore":""}            | targetScore
            {"dailyCount":10.5}           | dailyCount
            {"examDate":""}               | examDate
            {"examDate":[]}               | examDate
            {"examDate":[2099,1,13]}      | examDate
            {"examDate":20990113}         | examDate
            {"examDate":"2027-01-12"}     | examDate
            {"examDate":"+10000-01-01"}   | examDate
            {"examDate":"2027-02-30"}     | examDate
            {"dailyCount":15}             | dailyCount
            {"targetScore":700,"dailyCount":0} | dailyCount
            """)
    void 틀린_목표(String body, String field) throws Exception {
        goal(body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fields.length()").value(1)).andExpect(jsonPath("$.fields[0].name").value(field));
        assertThat(rows.count("learning_goal", "account_id = ?", id)).isZero();
    }

    @Test
    @DisplayName("[API 2장] KST로 날짜가 바뀌면 어제는 400이고 오늘은 저장된다")
    void 시험일은_KST로_본다() throws Exception {
        at(NOW.plusSeconds(1));   // KST 01-14 00:00:00, UTC로는 아직 01-13
        goal("{\"examDate\":\"2027-01-13\"}").andExpect(status().isBadRequest());
        goal("{\"examDate\":\"2027-01-14\"}").andExpect(status().isOk());
    }

    @Test
    @DisplayName("[API 2장] 시험일이 지나도 값은 남고 다른 칸을 바꿀 수 있다")
    void 시험일이_지나도_바꾼다() throws Exception {
        goal("{\"examDate\":\"2027-01-13\"}").andExpect(status().isOk());
        at(NOW.plusSeconds(1));
        goal("{\"dailyCount\":20}").andExpect(status().isOk()).andExpect(goalIs("null", "\"2027-01-13\"", "20"));
    }

    @Test
    @DisplayName("[D-099] 목표나 AI 동의를 저장해도 마지막으로 쓴 날을 적고 삭제를 알린 시각을 비운다")
    void 저장해도_쓴_날을_적는다() throws Exception {
        for (Callable<ResultActions> save : List.<Callable<ResultActions>>of(() -> goal("{}"), () -> aiConsent("{\"aiConsent\":false}"))) {
            jdbc.update("UPDATE account SET last_active_on = '2026-01-13', deletion_notified_at = ? WHERE id = ?", TestRows.AT, id);
            save.call().andExpect(status().isOk());
            assertThat(rows.count("account", "id = ? AND last_active_on = '2027-01-13' AND deletion_notified_at IS NULL", id)).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("[API 1-5] 처음 설정할 때 두 기기에서 다른 칸을 동시에 저장해도 둘 다 남고 줄은 하나다")
    void 동시에_저장한다() throws Exception {
        together(() -> goal("{\"targetScore\":800}"), () -> goal("{\"dailyCount\":30}"));
        assertThat(rows.count("learning_goal", "account_id = ? AND target_score = 800 AND daily_count = 30", id)).isEqualTo(1);
    }

    /** 둘을 함께 시작하고 모두 200인지 본다 */
    private static void together(Callable<ResultActions> first, Callable<ResultActions> second) throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<ResultActions>> results = List.of(first, second).stream().map(call -> pool.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return call.call();
            })).toList();
            for (Future<ResultActions> result : results) {
                result.get().andExpect(status().isOk());
            }
        }
    }

    // AI 분석 동의

    @Test
    @DisplayName("[D-048] 켜고 끌 때마다 이력이 한 줄이고, 같은 값을 다시 보내면 시각과 이력이 그대로다")
    void AI_동의를_켜고_끈다() throws Exception {
        String on = "{\"aiConsent\":true,\"consentVersion\":\"2026-12-v1\"}";
        aiConsent(on).andExpect(status().isOk()).andExpect(jsonPath("$.aiConsent").value(true));
        at(NOW.plusSeconds(5));
        aiConsent(on).andExpect(status().isOk());
        assertThat(profiles.getStudyProfile(id).aiConsentedAt()).isEqualTo(NOW);
        assertThat(rows.count("ai_consent_log", "account_id = ? AND agreed AND consent_version = '2026-12-v1' AND changed_at = '2027-01-13 14:59:59'", id))
                .isEqualTo(1);

        // 끌 때는 버전을 보지 않고, 보내도 남기지 않는다
        aiConsent("{\"aiConsent\":false,\"consentVersion\":\"old\"}").andExpect(status().isOk()).andExpect(jsonPath("$.aiConsent").value(false));
        aiConsent("{\"aiConsent\":false}").andExpect(status().isOk());
        assertThat(profiles.getStudyProfile(id).aiConsentedAt()).isNull();
        assertThat(rows.count("ai_consent_log", "account_id = ? AND NOT agreed AND consent_version IS NULL", id)).isEqualTo(1);
        assertThat(rows.count("ai_consent_log", "account_id = ?", id)).isEqualTo(2);
    }

    @Test
    @DisplayName("[D-048] 동시에 2번 켜도 이력은 한 줄이다")
    void 동시에_켠다() throws Exception {
        Callable<ResultActions> on = () -> aiConsent("{\"aiConsent\":true,\"consentVersion\":\"2026-12-v1\"}");
        together(on, on);
        assertThat(rows.count("ai_consent_log", "account_id = ?", id)).isEqualTo(1);
    }

    @ParameterizedTest
    @DisplayName("[docs#171] 켤 때 버전이 없거나 다르면 400이고 꺼진 채이며 이력이 없다")
    @ValueSource(strings = {"{\"aiConsent\":true}", "{\"aiConsent\":true,\"consentVersion\":null}", "{\"aiConsent\":true,\"consentVersion\":\"old\"}"})
    void 옛_버전으로는_켜지지_않는다(String body) throws Exception {
        aiConsent(body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields[0].name").value("consentVersion"));
        assertThat(rows.count("account", "id = ? AND ai_consented_at IS NULL", id)).isEqualTo(1);
        assertThat(rows.count("ai_consent_log", "account_id = ?", id)).isZero();
    }

    @Test
    @DisplayName("[API 1-4] 켤지 끌지 없으면 400이다")
    void 값이_없으면_400이다() throws Exception {
        aiConsent("{}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields[0].name").value("aiConsent"));
    }

    @Test
    @DisplayName("[API 2장] 동의의 글은 로그인하지 않아도 보이고 파일과 칸까지 같다")
    void 동의의_글을_준다() throws Exception {
        mvc.perform(get("/api/auth/consent")).andExpect(status().isOk())
                .andExpect(content().json(new ClassPathResource("consent.json").getContentAsString(StandardCharsets.UTF_8), JsonCompareMode.STRICT));
    }

    // 권한과 다른 도메인

    @Test
    @DisplayName("[API 1-8] 관리자는 내 정보만 보고 목표와 AI 동의는 403이다")
    void 관리자는_목표가_없다() throws Exception {
        for (String role : List.of("CONTENT_ADMIN", "OPS_ADMIN")) {
            id = rows.account(TestRows.unique() + "@example.com", null, role);
            rows.insert("learning_goal", "account_id", id, "target_score", 700, "updated_at", TestRows.AT);   // 학습자였을 때의 목표
            mvc.perform(get("/api/me").with(as(role))).andExpect(jsonPath("$.role").value(role)).andExpect(jsonPath("$.goal").isEmpty());
            for (String path : List.of("/api/me/goal", "/api/me/ai-consent")) {
                mvc.perform(put(path).with(as(role)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
            }
        }
    }

    @Test
    @DisplayName("[I01] 목표가 없으면 빈 값을 주고, 목표를 바꾼 시각은 값이 실제로 바뀔 때만 바뀐다")
    void 학습에_필요한_값을_준다() throws Exception {
        Instant joinedAt = Instant.parse("2027-01-13T00:00:00Z");
        assertThat(profiles.getStudyProfile(id)).isEqualTo(new StudyProfile(null, null, null, joinedAt, null, null));

        goal("{\"targetScore\":700,\"dailyCount\":20}");
        at(NOW.plusSeconds(5));
        goal("{\"targetScore\":700}");
        assertThat(profiles.getStudyProfile(id)).isEqualTo(new StudyProfile(700, null, 20, joinedAt, NOW, null));

        goal("{\"examDate\":\"2027-02-28\"}");
        assertThat(profiles.getStudyProfile(id)).isEqualTo(new StudyProfile(700, LocalDate.of(2027, 2, 28), 20, joinedAt, NOW.plusSeconds(5), null));
    }

    @Test
    @DisplayName("[I01] 계정 잠금은 부르는 쪽의 트랜잭션 안에서만 쓰고, 탈퇴한 계정이면 401이다")
    void 계정을_잠근다() throws Exception {
        assertThatThrownBy(() -> profiles.lockAccount(id)).isInstanceOf(IllegalTransactionStateException.class);
        transaction.executeWithoutResult(status -> {
            profiles.lockAccount(id);
            assertThat(jdbc.queryForList("SELECT id FROM account WHERE id = ? FOR UPDATE", id)).hasSize(1);
            try (ExecutorService other = Executors.newSingleThreadExecutor()) {
                assertThat(other.submit(() -> jdbc.queryForList("SELECT id FROM account WHERE id = ? FOR UPDATE SKIP LOCKED", id)).get()).isEmpty();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });

        jdbc.update("DELETE FROM account WHERE id = ?", id);
        assertGone(() -> transaction.executeWithoutResult(status -> profiles.lockAccount(id)));
        assertGone(() -> profiles.getStudyProfile(id));
        goal("{\"targetScore\":700}").andExpect(status().isUnauthorized());
        assertThat(rows.count("learning_goal", "account_id = ?", id)).isZero();
    }

    private static void assertGone(ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BaseException.class, e -> assertThat(e.errorCode()).isEqualTo(CommonErrorCode.UNAUTHENTICATED));
    }

    private void at(Instant now) {
        Mockito.when(clock.instant()).thenReturn(now);
    }

    private ResultActions login(String who, String password) throws Exception {
        return loginBody("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(who, password));
    }

    private ResultActions loginBody(String body) throws Exception {
        return mvc.perform(post("/api/auth/login").with(csrf()).with(request -> {
            request.setRemoteAddr(ip);
            return request;
        }).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    /** 횟수를 메모리에 세므로 테스트끼리 섞이지 않게 IP를 나눈다 */
    private static String nextIp() {
        return "203.0.113." + LAST_IP.incrementAndGet();
    }

    private ResultActions goal(String body) throws Exception {
        return mvc.perform(put("/api/me/goal").with(as("LEARNER")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions aiConsent(String body) throws Exception {
        return mvc.perform(put("/api/me/ai-consent").with(as("LEARNER")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private RequestPostProcessor as(String role) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(id, null, AuthorityUtils.createAuthorityList("ROLE_" + role)));
    }
}
