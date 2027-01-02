package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ready.toeic.account.application.port.AccountMailPort;
import com.ready.toeic.account.application.service.EmailCodeService;
import com.ready.toeic.account.application.service.PasswordHasher;
import com.ready.toeic.account.domain.CodePurpose;
import com.ready.toeic.account.presentation.dto.EmailCodeRequest;
import com.ready.toeic.account.presentation.dto.PasswordResetCodeRequest;
import com.ready.toeic.account.presentation.dto.PasswordResetRequest;
import com.ready.toeic.account.presentation.dto.SignupRequest;
import com.ready.toeic.global.security.LoginSession;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

/** 인증번호, 가입, 비밀번호 재설정을 실제 DB로 본다. */
@Import({TestcontainersConfiguration.class, SignupDbTest.Mails.class})
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class SignupDbTest {

    /** KST로 2027-01-13 23:30:00 */
    static final Instant NOW = Instant.parse("2027-01-13T14:30:00Z");
    static final String PASSWORD = "made up 비밀번호";
    static final String INVALID_CODE = "{\"code\":\"INVALID_EMAIL_CODE\",\"message\":\"인증번호가 맞지 않아요.\",\"fields\":[]}";
    static final String EXPIRED_CODE = "{\"code\":\"EXPIRED_EMAIL_CODE\",\"message\":\"인증번호가 만료됐어요.\",\"fields\":[]}";
    static final String TOO_MANY = "{\"code\":\"TOO_MANY_ATTEMPTS\",\"message\":\"잠시 뒤에 다시 시도해 주세요.\",\"fields\":[]}";
    static final String MAIL_LIMIT = "{\"code\":\"MAIL_LIMIT_REACHED\",\"message\":\"오늘은 메일을 더 보낼 수 없어요. 내일 다시 시도해 주세요.\",\"fields\":[]}";

    static final AtomicInteger LAST_IP = new AtomicInteger();

    /** purpose와 code가 null이면 "이미 가입했어요" */
    record Mail(String email, CodePurpose purpose, String code) {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Mails {

        static final BlockingQueue<Mail> SENT = new LinkedBlockingQueue<>();
        /** 메일이 나가기 전에 할 일. 늦게 가거나 실패하는 메일을 만든다 */
        static volatile Runnable before = () -> { };

        @Bean
        @Primary
        AccountMailPort fakeMail() {
            return new AccountMailPort() {
                @Override
                public void sendCode(String email, CodePurpose purpose, String code) {
                    before.run();
                    SENT.add(new Mail(email, purpose, code));
                }

                @Override
                public void sendAlreadySignedUp(String email) {
                    before.run();
                    SENT.add(new Mail(email, null, null));
                }
            };
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JsonMapper json;

    @Autowired
    PasswordHasher passwords;

    @Autowired
    EmailCodeService emailCodes;

    @Autowired
    ThreadPoolTaskExecutor mailThreads;

    @Autowired
    ScheduledTaskHolder scheduled;

    @MockitoSpyBean
    LoginSession session;

    @MockitoBean
    Clock clock;

    TestRows rows;
    String email;
    String ip;

    @BeforeEach
    void setUp() throws Exception {
        at(NOW);
        Mails.before = () -> { };
        await(() -> mailThreads.getActiveCount() == 0 && mailThreads.getQueueSize() == 0);   // 앞 테스트의 늦은 메일이 섞이지 않게 한다
        Mails.SENT.clear();
        jdbc.update("DELETE FROM email_send_count");
        rows = new TestRows(jdbc);
        email = TestRows.unique() + "@example.com";
        ip = "198.51.100." + LAST_IP.incrementAndGet();
    }

    // 가입

    @Test
    @DisplayName("[API 2장] 가입하면 201이고 로그인된 상태가 되며, 번호는 지우고 동의한 버전과 시각을 남긴다")
    void 가입한다() throws Exception {
        String code = signupCode();
        MvcResult result = signup(code).andExpect(status().isCreated()).andExpect(content().json("""
                {"name":"김토익","role":"LEARNER","aiConsent":false,"goal":null,"today":"2027-01-13","demo":false}""")).andReturn();

        long id = accountId();
        assertThat(result.getResponse().getContentAsString()).contains("\"accountId\":" + id + ",");
        mvc.perform(get("/api/me").cookie(result.getResponse().getCookies())).andExpect(status().isOk())
                .andExpect(content().json(result.getResponse().getContentAsString(), JsonCompareMode.STRICT));
        assertThat(rows.count("account", """
                id = ? AND role = 'LEARNER' AND consented_at = ? AND consent_version = '2026-12-v1' AND created_at = ?
                AND last_active_on = '2027-01-13' AND ai_consented_at IS NULL""", id, utc(NOW), utc(NOW))).isEqualTo(1);
        assertThat(rows.count("ai_consent_log", "account_id = ?", id)).isZero();
        assertThat(rows.count("email_code", "email = ?", email)).isZero();
    }

    @Test
    @DisplayName("[D-048] AI 분석에 동의하고 가입하면 시각과 이력을 한 줄 남긴다")
    void AI_동의와_함께_가입한다() throws Exception {
        signup(body(signupCode(), "aiConsent", true)).andExpect(status().isCreated()).andExpect(jsonPath("$.aiConsent").value(true));
        assertThat(rows.count("account", "id = ? AND ai_consented_at = ?", accountId(), utc(NOW))).isEqualTo(1);
        assertThat(rows.count("ai_consent_log", "account_id = ? AND agreed AND consent_version = '2026-12-v1' AND changed_at = ?",
                accountId(), utc(NOW))).isEqualTo(1);
    }

    @Test
    @DisplayName("[D-025] 가입 요청에 관리자 역할을 넣어도 학습자다")
    void 관리자로_가입할_수_없다() throws Exception {
        signup(body(signupCode(), "role", "OPS_ADMIN")).andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("LEARNER"));
        assertThat(rows.count("account", "email = ? AND role = 'LEARNER'", email)).isEqualTo(1);
    }

    @Test
    @DisplayName("[D-097] 이메일의 공백과 대소문자가 달라도 같은 번호를 쓰고, 이름은 앞뒤 공백을 빼고 비밀번호는 그대로 둔다")
    void 값을_다듬는다() throws Exception {
        send("/api/auth/email-codes", Map.of("email", " " + email.toUpperCase() + " ", "consentVersion", "2026-12-v1")).andExpect(status().isNoContent());
        String code = mail().code();
        signup(body(code, "email", email.toUpperCase() + " ", "name", "  김 토익 ", "password", "  spaces  12  ")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("김 토익"));
        assertThat(rows.count("account", "BINARY email = ?", email)).isEqualTo(1);
        login("spaces  12").andExpect(status().isUnauthorized());
        login("  spaces  12  ").andExpect(status().isOk());
    }

    @Test
    @DisplayName("[docs#171] 같은 번호로 동시에 가입해도 계정은 하나이고, 이어서 또 쓰면 400이다")
    void 동시에_가입한다() throws Exception {
        String code = signupCode();
        assertThat(together(Collections.nCopies(4, () -> signup(code).andReturn().getResponse().getStatus())))
                .containsOnlyOnce(201).allMatch(s -> List.of(201, 400, 409).contains(s));
        assertThat(rows.count("account", "email = ?", email)).isEqualTo(1);
        signup(code).andExpect(status().isBadRequest()).andExpect(content().json(INVALID_CODE, JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("[API 1-6] 번호를 받은 사이에 같은 이메일로 먼저 가입했으면 409이고, 번호가 틀리면 알려 주지 않는다")
    void 먼저_가입했다() throws Exception {
        String code = signupCode();
        rows.account(email, null, "LEARNER");
        signup(wrong(code)).andExpect(status().isBadRequest()).andExpect(content().json(INVALID_CODE, JsonCompareMode.STRICT));
        signup(code).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
        assertThat(rows.count("account", "email = ?", email)).isEqualTo(1);
    }

    @Test
    @DisplayName("[docs#171] 같은 IP에서 30명이 이어서 가입해도 막히지 않는다")
    void 서른_명이_이어서_가입한다() throws Exception {
        for (int i = 0; i < 30; i++) {
            email = TestRows.unique() + "@example.com";
            signup(signupCode()).andExpect(status().isCreated());
        }
    }

    @ParameterizedTest
    @DisplayName("[D-099] 가입할 때 문구 버전이 없거나 다르면 400이고, 인증번호는 그대로 쓸 수 있다")
    @ValueSource(strings = {"", "old"})
    void 옛_버전으로는_가입할_수_없다(String version) throws Exception {
        String code = signupCode();
        for (int i = 0; i < 6; i++) {
            signup(body(code, "consentVersion", version.isEmpty() ? null : version)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT")).andExpect(jsonPath("$.fields[0].name").value("consentVersion"));
        }
        signup(code).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("[D-097] 비밀번호는 10~64자다. 이모지도 한 글자로 센다")
    void 비밀번호의_길이() throws Exception {
        String code = signupCode();
        for (String wrong : List.of("", "가나다라마바사아자", "가".repeat(65), "😀".repeat(9), "😀".repeat(65))) {
            assertWrongField(signup(body(code, "password", wrong)), "password");
        }
        signup(body(code, "password", "가나다라마바사아자차")).andExpect(status().isCreated());
        email = TestRows.unique() + "@example.com";
        signup(body(signupCode(), "password", "😀".repeat(64))).andExpect(status().isCreated());
        login("😀".repeat(64)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("[D-097] 흔한 비밀번호는 대소문자를 바꿔도 가입과 재설정에서 거절하고, 인증번호는 그대로 쓸 수 있다")
    void 흔한_비밀번호() throws Exception {
        String code = signupCode();
        for (String common : List.of("1234567890", "password123", "PassWord123", "1q2w3e4r5t")) {
            assertWrongField(signup(body(code, "password", common)), "password");
        }
        signup(code).andExpect(status().isCreated());
        String reset = resetCode();
        assertWrongField(reset(reset, "Password123"), "newPassword");
        reset(reset, "another made up").andExpect(status().isNoContent());
    }

    @ParameterizedTest
    @DisplayName("[D-097] 이름은 1~30자이고 보이지 않는 글자만 있으면 거절한다")
    @ValueSource(strings = {"", "   ", "\u3164\u3164", "\u200B\u00A0", "\uFE0F", "\n\t", "일이삼사오육칠팔구십일이삼사오육칠팔구십일이삼사오육칠팔구십일"})
    void 틀린_이름(String name) throws Exception {
        assertWrongField(signup(body("000000", "name", name)), "name");
    }

    @Test
    @DisplayName("[D-097] 이름은 이모지로 30자까지 저장된다")
    void 가장_긴_이름() throws Exception {
        signup(body(signupCode(), "name", "😀".repeat(30))).andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("😀".repeat(30)));
    }

    @ParameterizedTest
    @DisplayName("[API 1-4] 빠지거나 형식이 다른 칸은 그 칸을 알린다")
    @CsvSource(delimiter = '|', nullValues = "null", textBlock = """
            name      | null
            email     | null
            email     | not-an-email
            email     | a@example.com@example.com
            password  | null
            emailCode | null
            emailCode | 12345
            emailCode | １２３４５６
            aiConsent | null
            """)
    void 틀린_가입_값(String field, String value) throws Exception {
        assertWrongField(signup(body("000000", field, value)), field);
    }

    @Test
    @DisplayName("[docs#171] 저장할 수 없는 글자가 있어도 500이 아니라 400이다")
    void 반쪽_글자() throws Exception {
        for (String field : List.of("name", "email", "password")) {
            String text = json.writeValueAsString(body("000000", field, "@@")).replace("@@", "abcdefghij\\ud800" + (field.equals("email") ? "@example.com" : ""));
            assertWrongField(raw("/api/auth/signup", text), field);
        }
    }

    @Test
    @DisplayName("[API 1-3] CSRF 토큰이 없으면 모두 403이고 아무것도 보내거나 세지 않는다")
    void 토큰이_없으면_403이다() throws Exception {
        Map<String, HttpMethod> apis = Map.of("email-codes", HttpMethod.POST, "signup", HttpMethod.POST, "password-resets", HttpMethod.PUT);
        for (var api : apis.entrySet()) {
            mvc.perform(request(api.getValue(), "/api/auth/" + api.getKey()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        }
        mvc.perform(request(HttpMethod.POST, "/api/auth/password-resets").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email)))).andExpect(status().isForbidden());
        assertThat(rows.count("email_send_count", "1 = 1")).isZero();
    }

    // 인증번호

    @Test
    @DisplayName("[docs#171] 인증번호가 틀림, 만료됨, 5번 틀림, 두 번 씀, 없음은 모두 400이고, 만료는 번호가 맞을 때만 알린다")
    void 번호를_거절한다() throws Exception {
        signup("000000").andExpect(status().isBadRequest()).andExpect(content().json(INVALID_CODE, JsonCompareMode.STRICT));

        String code = signupCode();
        at(NOW.plusSeconds(600));
        signup(wrong(code)).andExpect(status().isBadRequest()).andExpect(content().json(INVALID_CODE, JsonCompareMode.STRICT));
        signup(code).andExpect(status().isBadRequest()).andExpect(content().json(EXPIRED_CODE, JsonCompareMode.STRICT));

        code = signupCode();
        for (int i = 0; i < 5; i++) {
            signup(wrong(code)).andExpect(status().isBadRequest()).andExpect(content().json(INVALID_CODE, JsonCompareMode.STRICT));
        }
        signup(code).andExpect(status().isBadRequest()).andExpect(content().json(INVALID_CODE, JsonCompareMode.STRICT));
        assertThat(rows.count("account", "email = ?", email)).isZero();

        // 새로 받으면 다시 처음부터 센다. 4번 틀려도 5번째가 맞으면 된다
        at(NOW.plusSeconds(660));
        code = signupCode();
        for (int i = 0; i < 4; i++) {
            signup(wrong(code)).andExpect(status().isBadRequest());
        }
        at(NOW.plusSeconds(660 + 599));
        signup(code).andExpect(status().isCreated());
        signup(code).andExpect(status().isBadRequest()).andExpect(content().json(INVALID_CODE, JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("[D01] 동시에 20번 틀려도 5번까지만 세고, 그 뒤에는 맞는 번호도 쓸 수 없다")
    void 동시에_틀린다() throws Exception {
        String code = signupCode();
        together(Collections.nCopies(20, () -> signup(wrong(code)).andReturn().getResponse().getStatus()));
        assertThat(rows.count("email_code", "email = ? AND fail_count = 5", email)).isEqualTo(1);
        signup(code).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("[D-097] 다시 받으면 앞의 번호는 쓸 수 없다")
    void 마지막_번호만_쓴다() throws Exception {
        String first = signupCode();
        at(NOW.plusSeconds(60));
        String second = signupCode();
        if (!first.equals(second)) {
            signup(first).andExpect(status().isBadRequest());
        }
        signup(second).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("[docs#171] 가입용 번호로 재설정할 수 없고 그 반대도 같다")
    void 쓰임이_다르면_거절한다() throws Exception {
        String forSignup = signupCode();
        rows.account(email, null, "LEARNER");
        reset(forSignup, PASSWORD).andExpect(status().isBadRequest()).andExpect(content().json(INVALID_CODE, JsonCompareMode.STRICT));
        String forReset = resetCode();
        if (!forReset.equals(forSignup)) {
            signup(forReset).andExpect(status().isBadRequest()).andExpect(content().json(INVALID_CODE, JsonCompareMode.STRICT));
        }
        reset(forReset, PASSWORD).andExpect(status().isNoContent());
    }

    @ParameterizedTest
    @DisplayName("[API 2장] 번호를 청할 때 문구 버전이 없거나 다르면 400이고, 메일과 횟수가 없다. 가입한 이메일도 같다")
    @ValueSource(strings = {"", "old"})
    void 옛_버전으로는_번호를_보내지_않는다(String version) throws Exception {
        for (String who : List.of(email, registered())) {
            send("/api/auth/email-codes", version.isEmpty() ? Map.of("email", who) : Map.of("email", who, "consentVersion", version))
                    .andExpect(status().isBadRequest()).andExpect(content().json("""
                            {"code":"INVALID_INPUT","message":"입력한 내용을 확인해 주세요.",
                             "fields":[{"name":"consentVersion","message":"동의 내용이 바뀌었어요. 다시 확인해 주세요."}]}""", JsonCompareMode.STRICT));
        }
        assertNoMail();
        assertThat(rows.count("email_send_count", "1 = 1")).isZero();
        sendSignup(email).andExpect(status().isNoContent());
    }

    // 가입한 이메일인지 드러나지 않음

    @Test
    @DisplayName("[D01] 가입할 번호: 있는 이메일과 없는 이메일의 응답, 줄, 횟수가 같고, 있는 이메일에는 번호 없는 메일이 간다")
    void 가입_번호의_응답이_같다() throws Exception {
        String known = registered();
        assertSameForBoth(CodePurpose.SIGNUP, known);
        assertThat(Mails.SENT.stream().filter(m -> m.email().equals(known))).hasSize(10).allMatch(m -> m.code() == null);
        assertThat(Mails.SENT.stream().filter(m -> m.email().equals(email))).hasSize(10).allMatch(m -> m.code().matches("[0-9]{6}"));
    }

    @Test
    @DisplayName("[D01] 재설정할 번호: 있는 이메일과 없는 이메일의 응답, 줄, 횟수가 같고, 없는 이메일에는 메일이 가지 않는다")
    void 재설정_번호의_응답이_같다() throws Exception {
        String known = registered();
        assertSameForBoth(CodePurpose.RESET, known);
        assertThat(Mails.SENT).hasSize(10).allMatch(m -> m.email().equals(known) && m.purpose() == CodePurpose.RESET);
    }

    /** 1분 안에 다시 청함, 하루 11번째, 틀린 번호, 10분 뒤, 다음 날 */
    private void assertSameForBoth(CodePurpose purpose, String known) throws Exception {
        String unknown = email;
        for (String who : List.of(known, unknown)) {
            for (int i = 0; i < 10; i++) {
                at(NOW.plusSeconds(60 * i));
                askCode(purpose, who).andExpect(status().isNoContent()).andExpect(content().string("")).andExpect(header().doesNotExist("Retry-After"));
                if (i == 0) {
                    at(NOW.plusSeconds(59));
                    askCode(purpose, who).andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "1"))
                            .andExpect(content().json(TOO_MANY, JsonCompareMode.STRICT));
                }
            }
            at(NOW.plusSeconds(600));
            askCode(purpose, who).andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "1200"))   // 자정까지 20분
                    .andExpect(content().json(TOO_MANY, JsonCompareMode.STRICT));
            email = who;
            for (Instant when : List.of(NOW.plusSeconds(600), NOW.plusSeconds(1200))) {
                at(when);
                (purpose == CodePurpose.SIGNUP ? signup("000000") : reset("000000", PASSWORD))
                        .andExpect(status().isBadRequest()).andExpect(content().json(INVALID_CODE, JsonCompareMode.STRICT));
            }
            assertThat(rows.count("email_code", "email = ? AND purpose = ? AND fail_count = 2 AND expires_at = ?",
                    who, purpose.name(), utc(NOW.plusSeconds(540 + 600)))).isEqualTo(1);
        }
        email = unknown;
        assertThat(count(purpose.name(), "")).isEqualTo(20);
        assertThat(count("IP", ip)).isEqualTo(20);
        await(() -> Mails.SENT.size() >= (purpose == CodePurpose.SIGNUP ? 20 : 10));
        assertThat(Mails.SENT).hasSize(purpose == CodePurpose.SIGNUP ? 20 : 10);
    }

    @Test
    @DisplayName("[D-097] 하루 제한에 걸려도 마지막 번호는 쓸 수 있고, 가입과 재설정은 따로 센다")
    void 하루_제한에_걸려도_마지막_번호를_쓴다() throws Exception {
        String code = null;
        for (int i = 0; i < 10; i++) {
            at(NOW.plusSeconds(60 * i));
            code = signupCode();
        }
        at(NOW.plusSeconds(600));
        sendSignup(email.toUpperCase()).andExpect(status().isTooManyRequests());
        signup(code).andExpect(status().isCreated());
        reset(resetCode(), "another made up").andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("[D01] 메일이 늦거나 실패해도 응답은 기다리지 않고 같으며, 로그에 이메일과 번호가 없다")
    void 메일은_따로_보낸다(CapturedOutput output) throws Exception {
        CountDownLatch answered = new CountDownLatch(1);
        CountDownLatch failed = new CountDownLatch(2);
        Mails.before = () -> {
            try {
                answered.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            failed.countDown();
            throw new IllegalStateException("가짜 메일 오류");
        };
        String known = registered();
        sendSignup(email).andExpect(status().isNoContent());
        sendSignup(known).andExpect(status().isNoContent());
        assertThat(failed.getCount()).isEqualTo(2);   // 아직 메일이 끝나지 않았는데 답했다
        answered.countDown();
        assertThat(failed.await(10, TimeUnit.SECONDS)).isTrue();
        await(() -> output.toString().contains("sendCode(") && output.toString().contains("sendAlreadySignedUp("));
        assertThat(output).doesNotContain(email, known);
    }

    // 하루 한도

    @Test
    @DisplayName("[D-094] 가입 350번을 다 써도 재설정은 되고, 재설정은 100번까지다. 거절한 요청은 세지 않는다")
    void 종류마다_하루_한도가_있다() throws Exception {
        String known = registered();
        setCount("SIGNUP", "", 349);
        sendSignup(email).andExpect(status().isNoContent());
        for (String who : List.of("other-" + email, registered())) {
            sendSignup(who).andExpect(status().isTooManyRequests()).andExpect(header().doesNotExist("Retry-After"))
                    .andExpect(content().json(MAIL_LIMIT, JsonCompareMode.STRICT));
        }
        assertThat(count("SIGNUP", "")).isEqualTo(350);
        assertThat(count("IP", ip)).isEqualTo(1);
        assertThat(rows.count("email_code", "email = ?", "other-" + email)).isZero();

        setCount("RESET", "", 99);
        askCode(CodePurpose.RESET, known).andExpect(status().isNoContent());
        for (String who : List.of("other-" + email, registered())) {
            askCode(CodePurpose.RESET, who).andExpect(status().isTooManyRequests()).andExpect(content().json(MAIL_LIMIT, JsonCompareMode.STRICT));
        }
        assertThat(count("RESET", "")).isEqualTo(100);

        // 이메일의 1분 제한에도 넣지 않아, 날이 바뀌면 바로 받는다
        at(Instant.parse("2027-01-13T14:59:59Z"));
        sendSignup("other-" + email).andExpect(content().json(MAIL_LIMIT, JsonCompareMode.STRICT));
        at(Instant.parse("2027-01-13T15:00:00Z"));
        sendSignup("other-" + email).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT sent_count FROM email_send_count WHERE count_date = '2027-01-14' AND kind = 'SIGNUP'", Integer.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("[D-094] 한 IP는 가입과 재설정을 합쳐 100번까지이고, 넘으면 종류의 수도 올리지 않는다. 다른 IP는 된다")
    void IP마다_하루_한도가_있다() throws Exception {
        setCount("IP", ip, 99);
        sendSignup(email).andExpect(status().isNoContent());
        for (String who : List.of(email, registered())) {
            askCode(CodePurpose.RESET, who).andExpect(status().isTooManyRequests()).andExpect(content().json(MAIL_LIMIT, JsonCompareMode.STRICT));
        }
        assertThat(count("IP", ip)).isEqualTo(100);
        assertThat(count("RESET", "")).isZero();
        ip = "198.51.100." + LAST_IP.incrementAndGet();
        askCode(CodePurpose.RESET, email).andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("[D-094] 여러 이메일로 동시에 청해도 한도를 넘지 않고 오류가 없다")
    void 동시에_청해도_한도를_넘지_않는다() throws Exception {
        for (int round = 0; round < 20; round++) {
            jdbc.update("DELETE FROM email_send_count");   // IP의 줄은 매번 처음 생긴다
            setCount("RESET", "", 95);
            List<Callable<String>> all = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                String who = TestRows.unique() + "@example.com";
                CodePurpose purpose = i % 4 == 0 ? CodePurpose.SIGNUP : CodePurpose.RESET;
                all.add(() -> askCode(purpose, who).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
            }
            // 비밀번호와 함께 4개씩만 계산한다. 더 많이 보내면 느린 PC에서 차례를 기다리다 다른 429가 된다
            List<String> bodies = together(4, all);
            assertThat(bodies).containsOnly("", MAIL_LIMIT);
            assertThat(Collections.frequency(bodies, "")).isEqualTo(3 + 5);
            assertThat(count("RESET", "")).isEqualTo(100);
            assertThat(count("IP", ip)).isEqualTo(8);
        }
    }

    @Test
    @DisplayName("[D-094] 합쳐서 300번을 넘으면 경고 로그를 남긴다")
    void 많아지면_경고한다(CapturedOutput output) throws Exception {
        setCount("SIGNUP", "", 249);
        setCount("RESET", "", 50);
        sendSignup(email).andExpect(status().isNoContent());
        assertThat(output).doesNotContain("300번을 넘음");
        sendSignup("other-" + email).andExpect(status().isNoContent());
        assertThat(output).contains("300번을 넘음");
    }

    // 재설정

    @Test
    @DisplayName("[D-098] 비밀번호를 다시 정하면 모든 기기가 401이 되고, 막힌 로그인이 바로 풀린다")
    void 다시_정한다() throws Exception {
        email = registered();
        Cookie[] before = login(PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getCookies();
        mvc.perform(get("/api/me").cookie(before)).andExpect(status().isOk());
        for (int i = 0; i < 5; i++) {
            login("wrong");
        }
        login(PASSWORD).andExpect(status().isTooManyRequests());

        reset(resetCode(), "another made up").andExpect(status().isNoContent()).andExpect(content().string(""));

        mvc.perform(get("/api/me").cookie(before)).andExpect(status().isUnauthorized());
        login(PASSWORD).andExpect(status().isUnauthorized());
        login("another made up").andExpect(status().isOk());
    }

    @Test
    @DisplayName("[D-098] 옛 비밀번호를 확인한 로그인이 재설정 뒤에 끝나도 로그인되지 않는다")
    void 재설정과_겹친_로그인() throws Exception {
        email = registered();
        String code = resetCode();
        Mockito.doAnswer(start -> {   // 비밀번호는 맞았고 세션을 만들기 직전이다
            together(List.of(() -> reset(code, "another made up").andExpect(status().isNoContent())));
            return start.callRealMethod();
        }).when(session).start(Mockito.eq(accountId()), Mockito.any(), Mockito.any(), Mockito.any());
        login(PASSWORD).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("LOGIN_FAILED"));
        assertThat(rows.count("SPRING_SESSION", "PRINCIPAL_NAME = ?", Long.toString(accountId()))).isZero();
    }

    @Test
    @DisplayName("[docs#171] 번호 하나로 동시에 재설정해도 한 번만 바뀐다")
    void 동시에_재설정한다() throws Exception {
        email = registered();
        String code = resetCode();
        List<Callable<Integer>> all = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            String password = "another made up " + i;
            all.add(() -> reset(code, password).andReturn().getResponse().getStatus());
        }
        assertThat(together(all)).containsExactlyInAnyOrder(204, 400, 400, 400);
    }

    @Test
    @DisplayName("[D-097] 네 API 모두 이메일이 비거나 형식이 다르거나 255자면 400이고 아무것도 세지 않는다. 254자는 된다")
    void 이메일의_기준이_같다() throws Exception {
        String longest = TestRows.unique() + "@";
        longest += "a".repeat(254 - longest.length());
        for (String wrong : List.of("", " ", "not-an-email", "a@example.com\nBcc:b@example.com", "a" + longest)) {
            email = wrong;
            for (ResultActions result : List.of(sendSignup(wrong), askCode(CodePurpose.RESET, wrong), signup("000000"), reset("000000", PASSWORD))) {
                assertWrongField(result, "email");
            }
        }
        assertThat(rows.count("email_send_count", "1 = 1")).isZero();
        email = longest;
        assertWrongField(reset("12345", PASSWORD), "emailCode");
        signup(signupCode()).andExpect(status().isCreated());
        reset(resetCode(), "another made up").andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("[API 1-6] 문구 버전이 다르고 비밀번호도 흔하면 두 칸을 함께 알린다")
    void 틀린_칸을_모두_알린다() throws Exception {
        signup(body("000000", "consentVersion", "old", "password", "password123")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.length()").value(2))
                .andExpect(jsonPath("$.fields[0].name").value("consentVersion")).andExpect(jsonPath("$.fields[1].name").value("password"));
        signup(body("12345", "consentVersion", null)).andExpect(jsonPath("$.fields.length()").value(2));
    }

    @Test
    @DisplayName("[D-097] 재설정의 비밀번호도 10~64자이고, 거절해도 번호는 그대로다")
    void 재설정의_비밀번호_길이() throws Exception {
        email = registered();
        String code = resetCode();
        for (String wrong : List.of("123456789", "가".repeat(65))) {
            assertWrongField(reset(code, wrong), "newPassword");
        }
        reset(code, "가".repeat(64)).andExpect(status().isNoContent());
        reset(code, "가".repeat(64)).andExpect(status().isBadRequest()).andExpect(content().json(INVALID_CODE, JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("[D-105] 비밀번호가 없던 계정도 정할 수 있고, 다른 계정은 바뀌지 않는다")
    void 비밀번호가_없던_계정() throws Exception {
        String other = registered();
        rows.account(email, null, "LEARNER");
        reset(resetCode(), "another made up").andExpect(status().isNoContent());
        login("another made up").andExpect(status().isOk());
        email = other;
        login(PASSWORD).andExpect(status().isOk());
    }

    @Test
    @DisplayName("[D01] 가입하지 않은 이메일은 번호를 우연히 맞혀도 틀린 것과 같다")
    void 없는_이메일의_번호를_맞힌다() throws Exception {
        askCode(CodePurpose.RESET, email).andExpect(status().isNoContent());
        jdbc.update("UPDATE email_code SET code_hash = ? WHERE email = ?", passwords.hash("123456"), email);
        reset("123456", PASSWORD).andExpect(status().isBadRequest()).andExpect(content().json(INVALID_CODE, JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("[D01] DB가 같게 보는 전각 글자의 주소로 번호를 받아 남의 비밀번호를 바꿀 수 없다")
    void 비슷한_주소로_바꿀_수_없다() throws Exception {
        String victim = registered();
        String wide = victim.replace("example", "ｅxample");
        assertThat(rows.count("account", "email = ?", wide)).isEqualTo(1);

        askCode(CodePurpose.RESET, wide).andExpect(status().isNoContent());
        assertNoMail();
        jdbc.update("UPDATE email_code SET code_hash = ? WHERE email = ?", passwords.hash("123456"), wide);   // 번호를 알아냈다고 본다
        for (String who : List.of(victim, wide)) {
            email = who;
            reset("123456", "another made up").andExpect(status().isBadRequest());
        }
        email = victim;
        login(PASSWORD).andExpect(status().isOk());
    }

    // 남기는 것과 지우는 것

    @Test
    @DisplayName("[개발규칙 5장] DB와 로그에 비밀번호와 인증번호의 원문이 없고, 로그에는 이메일도 없다")
    void 원문을_남기지_않는다(CapturedOutput output) throws Exception {
        String code = signupCode();
        assertThat(jdbc.queryForObject("SELECT code_hash FROM email_code WHERE email = ?", String.class, email)).startsWith("$argon2").doesNotContain(code);
        signup(wrong(code));
        signup(code).andExpect(status().isCreated());
        String forReset = resetCode();
        reset(forReset, "another made up").andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT password_hash FROM account WHERE email = ?", String.class, email)).startsWith("$argon2");
        assertThat(output.toString()).doesNotContain(email, PASSWORD, "another made up")
                .doesNotContainPattern("\\b(" + code + "|" + forReset + ")\\b");
        assertThat(List.of(new EmailCodeRequest(email, "v"), new SignupRequest("김토익", email, PASSWORD, code, "v", true),
                new PasswordResetCodeRequest(email), new PasswordResetRequest(email, code, PASSWORD)).toString())
                .doesNotContain(email, PASSWORD, code, "김토익");
    }

    @Test
    @DisplayName("[개발규칙 5장] 만료된 지 1시간이 지난 번호와 지난 날의 횟수만 지운다")
    void 오래된_것을_지운다() throws Exception {
        sendSignup(email).andExpect(status().isNoContent());
        at(Instant.parse("2027-01-13T14:59:59Z"));
        deleteOld();
        assertThat(count("SIGNUP", "")).isEqualTo(1);
        at(Instant.parse("2027-01-13T15:00:00Z"));
        deleteOld();
        assertThat(rows.count("email_send_count", "1 = 1")).isZero();

        at(NOW.plusSeconds(600 + 3600));
        deleteOld();
        assertThat(rows.count("email_code", "email = ?", email)).isEqualTo(1);
        at(NOW.plusSeconds(600 + 3600).plusMillis(1));
        deleteOld();
        assertThat(rows.count("email_code", "email = ?", email)).isZero();

        assertThat(scheduled.getScheduledTasks()).filteredOn(t -> t.toString().endsWith("EmailCodeService.deleteOld"))
                .singleElement().satisfies(t -> assertThat(((CronTask) t.getTask()).getExpression()).isEqualTo("0 10 * * * *"));
    }

    private void deleteOld() {
        ReflectionTestUtils.invokeMethod(emailCodes, "deleteOld");
    }

    private void at(Instant now) {
        Mockito.when(clock.instant()).thenReturn(now);
    }

    /** DB에는 UTC로 저장한다 */
    private static String utc(Instant at) {
        return at.toString().replace("T", " ").replace("Z", "");
    }

    private String registered() {
        String who = TestRows.unique() + "@example.com";
        rows.account(who, passwords.hash(PASSWORD), "LEARNER");
        return who;
    }

    private long accountId() {
        return jdbc.queryForObject("SELECT id FROM account WHERE email = ?", Long.class, email);
    }

    private void setCount(String kind, String ofIp, int count) {
        rows.insert("email_send_count", "count_date", TestRows.DAY, "kind", kind, "ip", ofIp, "sent_count", count);
    }

    private int count(String kind, String ofIp) {
        return jdbc.queryForObject("SELECT sent_count FROM email_send_count WHERE count_date = ? AND kind = ? AND ip = ?",
                Integer.class, TestRows.DAY, kind, ofIp);
    }

    private static String wrong(String code) {
        return code.equals("111111") ? "222222" : "111111";
    }

    private static Mail mail() throws InterruptedException {
        Mail mail = Mails.SENT.poll(10, TimeUnit.SECONDS);
        assertThat(mail).isNotNull();
        return mail;
    }

    /** 메일은 따로 나가므로 조금 기다려 본다 */
    private static void assertNoMail() throws InterruptedException {
        assertThat(Mails.SENT.poll(300, TimeUnit.MILLISECONDS)).isNull();
    }

    private static void await(Callable<Boolean> done) throws Exception {
        for (int i = 0; i < 200 && !done.call(); i++) {
            TimeUnit.MILLISECONDS.sleep(50);
        }
        assertThat(done.call()).isTrue();
    }

    private String signupCode() throws Exception {
        sendSignup(email).andExpect(status().isNoContent());
        Mail mail = mail();
        assertThat(mail).isEqualTo(new Mail(email, CodePurpose.SIGNUP, mail.code()));
        return mail.code();
    }

    private String resetCode() throws Exception {
        askCode(CodePurpose.RESET, email).andExpect(status().isNoContent());
        Mail mail = mail();
        assertThat(mail).isEqualTo(new Mail(email, CodePurpose.RESET, mail.code()));
        return mail.code();
    }

    private ResultActions sendSignup(String who) throws Exception {
        return send("/api/auth/email-codes", Map.of("email", who, "consentVersion", "2026-12-v1"));
    }

    private ResultActions askCode(CodePurpose purpose, String who) throws Exception {
        return purpose == CodePurpose.SIGNUP ? sendSignup(who) : send("/api/auth/password-resets", Map.of("email", who));
    }

    private Map<String, Object> body(String code, Object... changes) {
        Map<String, Object> body = new HashMap<>(Map.of("name", "김토익", "email", email, "password", PASSWORD,
                "emailCode", code, "consentVersion", "2026-12-v1", "aiConsent", false));
        for (int i = 0; i < changes.length; i += 2) {
            body.put((String) changes[i], changes[i + 1]);
        }
        return body;
    }

    private ResultActions signup(String code) throws Exception {
        return signup(body(code));
    }

    private ResultActions signup(Map<String, Object> body) throws Exception {
        return send("/api/auth/signup", body);
    }

    private ResultActions reset(String code, String newPassword) throws Exception {
        return perform(HttpMethod.PUT, "/api/auth/password-resets", json.writeValueAsString(Map.of("email", email, "emailCode", code, "newPassword", newPassword)));
    }

    private ResultActions login(String password) throws Exception {
        return send("/api/auth/login", Map.of("email", email, "password", password));
    }

    private ResultActions send(String path, Map<String, ?> body) throws Exception {
        return raw(path, json.writeValueAsString(body));
    }

    private ResultActions raw(String path, String body) throws Exception {
        return perform(HttpMethod.POST, path, body);
    }

    private ResultActions perform(HttpMethod method, String path, String body) throws Exception {
        String from = ip;
        return mvc.perform(request(method, path).with(csrf()).with(r -> {
            r.setRemoteAddr(from);
            return r;
        }).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static void assertWrongField(ResultActions result, String field) throws Exception {
        result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.fields.length()").value(1)).andExpect(jsonPath("$.fields[0].name").value(field));
    }

    private static <T> List<T> together(List<Callable<T>> works) throws Exception {
        return together(works.size(), works);
    }

    private static <T> List<T> together(int threads, List<Callable<T>> works) throws Exception {
        List<T> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (Future<T> result : pool.invokeAll(works)) {
                results.add(result.get());
            }
        }
        return results;
    }
}
