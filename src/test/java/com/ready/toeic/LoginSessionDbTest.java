package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;

import com.ready.toeic.account.application.service.PasswordHasher;
import com.ready.toeic.global.security.CurrentRole;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 진짜 Tomcat에서 쿠키, 세션, IP를 본다. 로그인, 로그아웃, 내 정보는 진짜 API를 쓴다. */
@Import({TestcontainersConfiguration.class, LoginSessionDbTest.Api.class})
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {"management.server.port=0", "spring.servlet.multipart.max-file-size=1KB"})
@ExtendWith(OutputCaptureExtension.class)
class LoginSessionDbTest {

    static final Instant NOW = Instant.parse("2027-01-13T00:00:00Z");

    @LocalServerPort
    int port;

    @MockitoBean
    Clock clock;

    @MockitoSpyBean
    CurrentRole currentRole;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PasswordHasher passwords;

    long accountId;
    String email;

    final HttpClient client = HttpClient.newHttpClient();
    final Map<String, String> cookies = new HashMap<>();

    @BeforeEach
    void setUp() {
        Mockito.when(clock.instant()).thenReturn(NOW);
    }

    @Test
    @DisplayName("[개발규칙 5장] 로그인하면 세션과 CSRF 토큰이 바뀌고 세션 쿠키는 HttpOnly, Secure, SameSite=Lax다")
    void 로그인하면_세션이_바뀐다() throws Exception {
        send("GET", "/api/me");
        login("LEARNER");
        String firstSession = cookies.get("JSESSIONID");
        String firstToken = cookies.get("XSRF-TOKEN");

        HttpResponse<String> again = login("LEARNER");

        assertThat(cookies.get("JSESSIONID")).isNotEqualTo(firstSession);
        assertThat(cookies.get("XSRF-TOKEN")).isNotEqualTo(firstToken);
        assertThat(again.headers().allValues("Set-Cookie")).filteredOn(c -> c.startsWith("JSESSIONID")).singleElement().asString()
                .contains("HttpOnly", "Secure", "SameSite=Lax", "Max-Age=7776000");
        assertThat(send("GET", "/api/me").body()).startsWith("{\"accountId\":" + accountId + ",");

        cookies.put("JSESSIONID", firstSession);
        assertThat(send("GET", "/api/me").statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("[개발규칙 5장] 로그아웃하면 세션이 끝나고, 받은 새 토큰으로 바로 다시 로그인할 수 있다")
    void 로그아웃하면_끝난다() throws Exception {
        send("GET", "/api/me");
        login("LEARNER");
        String session = cookies.get("JSESSIONID");
        String token = cookies.get("XSRF-TOKEN");

        assertThat(send("POST", "/api/auth/logout").statusCode()).isEqualTo(204);
        assertThat(cookies.get("XSRF-TOKEN")).isNotEqualTo(token);

        cookies.put("JSESSIONID", session);
        assertThat(send("GET", "/api/me").statusCode()).isEqualTo(401);
        assertThat(login("LEARNER").statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("[D-098] 로그아웃은 그 기기만 한다")
    void 다른_기기는_이어진다() throws Exception {
        send("GET", "/api/me");
        login("LEARNER");
        Map<String, String> phone = new HashMap<>(cookies);
        cookies.remove("JSESSIONID");
        loginAgain();
        send("POST", "/api/auth/logout");
        assertThat(send("GET", "/api/me").statusCode()).isEqualTo(401);

        cookies.putAll(phone);
        assertThat(send("GET", "/api/me").statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("[D-098] 계속 써도 학습자는 90일, 관리자는 12시간이 되면 401이다")
    void 최장_시간이_지나면_끝난다() throws Exception {
        assertExpiresAt("LEARNER", Duration.ofDays(90));
        assertExpiresAt("CONTENT_ADMIN", Duration.ofHours(12));
        assertExpiresAt("OPS_ADMIN", Duration.ofHours(12));
    }

    private void assertExpiresAt(String role, Duration max) throws Exception {
        Mockito.when(clock.instant()).thenReturn(NOW);
        cookies.clear();
        send("GET", "/api/me");
        login(role);
        Mockito.when(clock.instant()).thenReturn(NOW.plus(max).minusMillis(1));
        assertThat(send("GET", "/api/me").statusCode()).isEqualTo(200);
        Mockito.when(clock.instant()).thenReturn(NOW.plus(max));
        assertThat(send("GET", "/api/me").statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("[API 1-8] 역할이 바뀌거나 계정이 없어지면 다음 요청은 401이다")
    void 역할은_지금_값을_본다() throws Exception {
        for (String change : List.of("UPDATE account SET role = 'LEARNER' WHERE id = ?", "DELETE FROM account WHERE id = ?")) {
            cookies.clear();
            send("GET", "/api/me");
            login("CONTENT_ADMIN");
            assertThat(send("GET", "/api/me").statusCode()).isEqualTo(200);
            jdbc.update(change, accountId);
            assertThat(send("GET", "/api/me").statusCode()).isEqualTo(401);
        }
    }

    @Test
    @DisplayName("[API 1-6] 역할을 확인하다 DB가 끊겨도 500 INTERNAL_ERROR이고 DB 오류의 글은 로그에 없다")
    void 역할을_확인하지_못하면_500이다(CapturedOutput output) throws Exception {
        send("GET", "/api/me");
        login("LEARNER");
        Mockito.doThrow(new DataAccessResourceFailureException("query", new SQLException("secret-detail", "08S01", 0))).when(currentRole).find(accountId);
        HttpResponse<String> response = send("GET", "/api/me");
        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).isEqualTo("{\"code\":\"INTERNAL_ERROR\",\"message\":\"잠시 뒤 다시 시도해 주세요.\",\"fields\":[]}");
        assertThat(output).contains("SQLState 08S01").doesNotContain("secret-detail");
    }

    @Test
    @DisplayName("[API 1-6] 파일이 너무 크면 413 FILE_TOO_LARGE다")
    void 큰_파일은_413이다() throws Exception {
        send("GET", "/api/me");
        login("CONTENT_ADMIN");
        String file = "--b\r\nContent-Disposition: form-data; name=\"file\"; filename=\"sample.csv\"\r\n\r\n" + "a".repeat(2000) + "\r\n--b--\r\n";
        HttpResponse<String> response = send("POST", "/api/admin/words/import", file, "Content-Type", "multipart/form-data; boundary=b");
        assertThat(response.statusCode()).isEqualTo(413);
        assertThat(response.body()).isEqualTo("{\"code\":\"FILE_TOO_LARGE\",\"message\":\"파일이 너무 커요.\",\"fields\":[]}");
    }

    @Test
    @DisplayName("[D-098] 쓰지 않으면 학습자는 14일, 관리자는 2시간 뒤에 끝나게 정한다")
    void 쓰지_않는_시간을_정한다() throws Exception {
        send("GET", "/api/me");
        for (Map.Entry<String, String> idle : Map.of("LEARNER", "1209600", "CONTENT_ADMIN", "7200", "OPS_ADMIN", "7200").entrySet()) {
            login(idle.getKey());
            assertThat(send("PUT", "/api/me/password").body()).isEqualTo(idle.getValue());
        }
    }

    @Test
    @DisplayName("[API 1-1] 로그인하지 않은 요청은 세션을 만들지 않는다")
    void 로그인_전에는_세션이_없다() throws Exception {
        send("GET", "/api/me");
        assertThat(cookies).containsOnlyKeys("XSRF-TOKEN");
    }

    @Test
    @DisplayName("[#167] 사용자가 지어낸 IP는 쓰지 않고 CloudFront와 ALB가 뒤에 붙인 값을 쓴다")
    void 지어낸_IP를_믿지_않는다() throws Exception {
        send("GET", "/api/me");
        login("LEARNER");
        // 지어낸 값, CloudFront가 붙인 사용자 주소, ALB가 붙인 CloudFront의 VPC 안 주소
        assertThat(send("GET", "/api/me/plan", "", "X-Forwarded-For", "198.51.100.1, 203.0.113.9, 10.0.0.5").body()).isEqualTo("203.0.113.9");
    }

    @Test
    @DisplayName("[개발규칙 5장] 로그인해도 앱 포트에 Actuator가 없다")
    void 로그인해도_Actuator가_없다() throws Exception {
        send("GET", "/api/me");
        login("OPS_ADMIN");
        assertThat(List.of(send("GET", "/actuator/health").statusCode(), send("GET", "/actuator/prometheus").statusCode())).containsOnly(404);
    }

    @Test
    @DisplayName("[API 1-6] MVC에 닿기 전에 거절된 요청도 같은 모양이고 요청 번호가 있다")
    void 필터의_오류도_같은_모양이다() throws Exception {
        HttpResponse<String> rejected = send("GET", "/api//me");
        assertThat(rejected.statusCode()).isEqualTo(400);
        assertThat(rejected.body()).isEqualTo("{\"code\":\"INVALID_INPUT\",\"message\":\"입력한 내용을 확인해 주세요.\",\"fields\":[]}");
        assertThat(rejected.headers().allValues("X-Request-Id")).hasSize(1);
    }

    @Test
    @DisplayName("[D-083] 운영이 아니면 API 명세와 화면이 열린다")
    void 개발에서는_명세가_열린다() throws Exception {
        assertThat(send("GET", "/v3/api-docs").statusCode()).isEqualTo(200);
        assertThat(send("GET", "/swagger-ui/index.html").statusCode()).isEqualTo(200);
    }

    /** 그 역할의 계정을 새로 만들어 로그인한다 */
    private HttpResponse<String> login(String role) throws Exception {
        email = TestRows.unique() + "@example.com";
        accountId = new TestRows(jdbc).account(email, passwords.hash("made-up-password"), role);
        return loginAgain();
    }

    private HttpResponse<String> loginAgain() throws Exception {
        return send("POST", "/api/auth/login", "{\"email\":\"%s\",\"password\":\"made-up-password\"}".formatted(email),
                "Content-Type", "application/json");
    }

    private HttpResponse<String> send(String method, String path) throws Exception {
        return send(method, path, "");
    }

    /** 쿠키를 브라우저처럼 보관하고, 쓰기에는 토큰을 헤더에 넣는다. HttpClient의 쿠키 상자는 http에서 Secure 쿠키를 보내지 않는다 */
    private HttpResponse<String> send(String method, String path, String body, String... headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (headers.length > 0) {
            request.headers(headers);
        }
        if (!cookies.isEmpty()) {
            request.header("Cookie", String.join("; ", cookies.entrySet().stream().map(c -> c.getKey() + "=" + c.getValue()).toList()));
        }
        if (!method.equals("GET")) {
            request.header("X-XSRF-TOKEN", cookies.get("XSRF-TOKEN"));
        }
        HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        response.headers().allValues("Set-Cookie").forEach(c -> {
            String[] pair = c.split(";")[0].split("=", 2);
            cookies.put(pair[0], pair[1]);
        });
        return response;
    }

    @RestController
    static class Api {

        /** 어느 역할이든 부를 수 있는 주소를 빌려 쓴다 */
        @PutMapping("/api/me/password")
        int idleSeconds(HttpServletRequest request) {
            return request.getSession().getMaxInactiveInterval();
        }

        @PostMapping("/api/admin/words/import")
        void upload(@RequestParam MultipartFile file) {
        }

        @GetMapping("/api/me/plan")
        String ip(HttpServletRequest request) {
            return request.getRemoteAddr();
        }
    }
}
