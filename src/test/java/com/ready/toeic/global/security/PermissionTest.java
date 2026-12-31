package com.ready.toeic.global.security;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ready.toeic.global.SecurityTestConfig;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** docs의 API명세서 1-8 표와 같은지 본다. 여기에는 API가 없으므로 통과한 요청은 404가 된다. */
@WebMvcTest(controllers = PermissionTest.UnlistedApi.class)
@Import({SecurityTestConfig.class, PermissionTest.UnlistedApi.class})
class PermissionTest {

    private static final int OK = 404;

    @Autowired
    MockMvc mvc;

    @ParameterizedTest(name = "{0} {1}")
    @DisplayName("[API 1-8] 로그인 안 함, 학습자, 콘텐츠 관리자, 운영 관리자가 받는 상태가 권한표와 같다")
    @CsvSource(textBlock = """
            GET,    /api/auth/consent,                        ALL
            POST,   /api/auth/email-codes,                    ALL
            POST,   /api/auth/signup,                         ALL
            POST,   /api/auth/login,                          ALL
            POST,   /api/auth/password-resets,                ALL
            PUT,    /api/auth/password-resets,                ALL
            POST,   /api/auth/logout,                         LOGIN
            GET,    /api/me,                                  LOGIN
            PUT,    /api/me/password,                         LOGIN
            PUT,    /api/me/goal,                             LEARNER
            PUT,    /api/me/ai-consent,                       LEARNER
            DELETE, /api/me,                                  LEARNER
            GET,    /api/me/plan,                             LEARNER
            GET,    /api/me/progress,                         LEARNER
            GET,    /api/me/analysis,                         LEARNER
            POST,   /api/study/today,                         LEARNER
            POST,   /api/study/free,                          LEARNER
            POST,   /api/study/short-diagnosis,               LEARNER
            POST,   /api/study/items/1/answer,                LEARNER
            GET,    /api/answers,                             LEARNER
            GET,    /api/answers/1,                           LEARNER
            PUT,    /api/answers/1/cause,                     LEARNER
            POST,   /api/answers/1/report,                    LEARNER
            GET,    /api/reviews,                             LEARNER
            GET,    /api/reviews/today,                       LEARNER
            POST,   /api/reviews/1/answer,                    LEARNER
            POST,   /api/reviews/1/early-practice,            LEARNER
            GET,    /api/words,                               LEARNER
            POST,   /api/words/today,                         LEARNER
            POST,   /api/words/items/1/answer,                LEARNER
            GET,    /api/lessons/today,                       LEARNER
            GET,    /api/lessons/1,                           LEARNER
            GET,    /api/admin/questions,                     CONTENT_ADMIN
            GET,    /api/admin/question-stock,                CONTENT_ADMIN
            GET,    /api/admin/words,                         CONTENT_ADMIN
            GET,    /api/admin/lessons,                       CONTENT_ADMIN
            GET,    /api/admin/question-reports,              CONTENT_ADMIN
            POST,   /api/admin/questions/import,              CONTENT_ADMIN
            POST,   /api/admin/words/import,                  CONTENT_ADMIN
            POST,   /api/admin/lessons/import,                CONTENT_ADMIN
            GET,    /api/admin/questions/1,                   CONTENT_ADMIN
            PATCH,  /api/admin/questions/1,                   CONTENT_ADMIN
            PUT,    /api/admin/questions/1/explanation,       CONTENT_ADMIN
            PUT,    /api/admin/questions/1/replacement,       CONTENT_ADMIN
            PATCH,  /api/admin/words/1,                       CONTENT_ADMIN
            PATCH,  /api/admin/lessons/1,                     CONTENT_ADMIN
            POST,   /api/admin/question-reports/1/close,      CONTENT_ADMIN
            """)
    void 권한표와_같다(String method, String path, String who) {
        assertAll(
                () -> mvc.perform(call(method, path)).andExpect(status().is(who.equals("ALL") ? OK : 401)),
                () -> check(method, path, Role.LEARNER, who),
                () -> check(method, path, Role.CONTENT_ADMIN, who),
                () -> check(method, path, Role.OPS_ADMIN, who));
    }

    private void check(String method, String path, Role role, String who) throws Exception {
        boolean allowed = who.equals("ALL") || who.equals("LOGIN") || who.equals(role.name());
        mvc.perform(call(method, path).with(user("12").roles(role.name()))).andExpect(status().is(allowed ? OK : 403))
                .andExpect(jsonPath("$.code").value(allowed ? "NOT_FOUND" : "FORBIDDEN"));
    }

    @Test
    @DisplayName("[API 1-8] 만들었는데 표에 없는 API는 로그인하지 않으면 401, 로그인하면 어느 역할이든 403이다")
    void 표에_없는_API는_막는다() throws Exception {
        mvc.perform(get("/api/unlisted")).andExpect(status().isUnauthorized());
        for (Role role : Role.values()) {
            mvc.perform(get("/api/unlisted").with(user("12").roles(role.name()))).andExpect(status().isForbidden())
                    .andExpect(content().json("{\"code\":\"FORBIDDEN\",\"message\":\"볼 수 없는 화면이에요.\",\"fields\":[]}", JsonCompareMode.STRICT));
        }
    }

    @Test
    @DisplayName("[API 1-6] 토큰이 없거나 틀린 쓰기는 로그인과 역할보다 먼저 403 CSRF_INVALID다")
    void 토큰을_먼저_본다() throws Exception {
        for (MockHttpServletRequestBuilder write : List.of(post("/api/study/today"), post("/api/auth/login").with(csrf().asHeader().useInvalidToken()),
                post("/api/study/today").with(user("12").roles("CONTENT_ADMIN")))) {
            mvc.perform(write).andExpect(status().isForbidden()).andExpect(content().json("{\"code\":\"CSRF_INVALID\",\"message\":\"요청을 확인하지 못했어요. 다시 시도해 주세요.\",\"fields\":[]}", JsonCompareMode.STRICT));
        }
    }

    @Test
    @DisplayName("[API 1-1] 로그인하지 않은 GET /api/me도 401과 함께 XSRF-TOKEN 쿠키와 보안 헤더를 준다")
    void 쿠키와_보안_헤더를_준다() throws Exception {
        mvc.perform(get("/api/me").header("X-Request-Id", "made-by-client"))
                .andExpect(status().isUnauthorized())
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andExpect(cookie().httpOnly("XSRF-TOKEN", false))
                .andExpect(cookie().secure("XSRF-TOKEN", true))
                .andExpect(cookie().attribute("XSRF-TOKEN", "SameSite", "Lax"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("X-Request-Id", org.hamcrest.Matchers.matchesPattern("[0-9a-f-]{36}")));
    }

    private static MockHttpServletRequestBuilder call(String method, String path) {
        return request(HttpMethod.valueOf(method), path).with(csrf());
    }

    @RestController
    static class UnlistedApi {
        @GetMapping("/api/unlisted")
        void unlisted() {
        }
    }
}
