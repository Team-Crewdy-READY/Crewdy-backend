package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;

import com.ready.toeic.account.application.service.PasswordHasher;
import com.ready.toeic.global.security.CurrentRole;
import com.ready.toeic.global.security.LoginSession;
import com.ready.toeic.global.security.Role;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.testcontainers.mysql.MySQLContainer;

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

    final HttpClient client = HttpClient.newHttpClient();
    Map<String, String> cookies = new HashMap<>();

    @Autowired
    LoginSession loginSession;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MySQLContainer mysql;

    @Autowired
    PasswordHasher passwords;

    /** 지금 로그인하는 계정 */
    long accountId;
    String email;

    @Autowired
    MeterRegistry metrics;

    @BeforeEach
    void setUp() {
        Mockito.when(clock.instant()).thenReturn(NOW);
        jdbc.update("DELETE FROM SPRING_SESSION");
        newAccount("LEARNER");
    }

    @Test
    @DisplayName("[D-076] 서버를 다시 켜도 로그인이 이어지고, 세션의 계정 이름 칸에는 계정 번호만 있다")
    void 다시_켜도_로그인이_이어진다() throws Exception {
        Mockito.when(clock.instant()).thenReturn(Instant.now());   // 다시 켠 앱은 진짜 시계를 쓴다
        device();
        assertThat(jdbc.queryForList("SELECT PRINCIPAL_NAME FROM SPRING_SESSION", String.class)).containsOnly(Long.toString(accountId));

        try (var restarted = new SpringApplicationBuilder(RestartedApp.class).run("--server.port=0", "--management.server.port=0",
                "--spring.datasource.url=" + mysql.getJdbcUrl(), "--spring.datasource.username=" + mysql.getUsername(),
                "--spring.datasource.password=" + mysql.getPassword())) {
            port = restarted.getEnvironment().getRequiredProperty("local.server.port", Integer.class);
            assertThat(send("GET", "/api/me").body()).startsWith("{\"accountId\":" + accountId + ",");
        }
    }

    @Test
    @DisplayName("[D-098] 6번째로 로그인하면 가장 오래 쓰지 않은 기기만 끊긴다")
    void 다섯_대까지_함께_쓴다() throws Exception {
        List<Map<String, String>> devices = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            at(NOW.plusSeconds(i));
            devices.add(device());
        }
        // 먼저 로그인한 기기를 다시 쓰면 두 번째 기기가 가장 오래 쓰지 않은 것이 된다
        at(NOW.plusSeconds(10));
        assertThat(status(devices.get(0))).isEqualTo(200);
        // 화면이 저절로 보낸 요청은 쓴 것이 아니라서 두 번째 기기가 그대로 가장 오래됐다
        at(NOW.plusSeconds(11));
        cookies = devices.get(1);
        assertThat(send("GET", "/api/me", "", "X-Background", "true").statusCode()).isEqualTo(200);

        devices.add(device());

        assertThat(devices.stream().map(this::status)).containsExactly(200, 401, 200, 200, 200, 200);
    }

    @Test
    @DisplayName("[D-098] 최장 시간이 지난 기기는 5대에 세지 않고 지우고, 세션은 최장 시간보다 오래 남지 않는다")
    void 끝난_기기는_세지_않는다() throws Exception {
        at(NOW);
        Map<String, String> ended = device();
        for (int day = 10; day <= 80; day += 10) {
            at(NOW.plus(Duration.ofDays(day)));
            assertThat(status(ended)).isEqualTo(200);
        }
        at(NOW.plus(Duration.ofDays(88)));
        List<Map<String, String>> devices = new ArrayList<>(List.of(device(), device(), device(), device()));
        // 곧 끝날 기기가 가장 최근에 쓴 기기다. 하루 남았으므로 하루 뒤까지만 남긴다
        at(NOW.plus(Duration.ofDays(89)));
        assertThat(status(ended)).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT MIN(MAX_INACTIVE_INTERVAL) FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?", Integer.class, accountId))
                .isEqualTo(86401);
        // 저절로 보낸 요청은 남은 시간을 줄이지도 않는다
        at(NOW.plus(Duration.ofDays(89)).plusSeconds(43200));
        assertThat(send("GET", "/api/me", "", "X-Background", "true").statusCode()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT MIN(MAX_INACTIVE_INTERVAL) FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?", Integer.class, accountId))
                .isEqualTo(86401);

        at(NOW.plus(Duration.ofDays(90)));
        devices.add(device());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?", Integer.class, accountId)).isEqualTo(5);
        assertThat(devices.stream().map(this::status)).containsOnly(200);
        assertThat(status(ended)).isEqualTo(401);
    }

    @Test
    @DisplayName("[D-098] 같은 계정으로 동시에 로그인해도 세션은 5개다")
    void 동시에_로그인해도_다섯_개다() {
        for (int round = 0; round < 5; round++) {
            // 기기마다 IP가 다르다. 같으면 동시에 확인 중인 것도 세어 5번을 넘은 요청이 429가 된다
            List<CompletableFuture<HttpResponse<Void>>> logins = IntStream.range(0, 8).mapToObj(i -> client.sendAsync(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/login"))
                            .headers("Cookie", "XSRF-TOKEN=t", "X-XSRF-TOKEN", "t", "Content-Type", "application/json", "X-Forwarded-For", "203.0.113." + i)
                            .POST(HttpRequest.BodyPublishers.ofString(credentials())).build(), HttpResponse.BodyHandlers.discarding())).toList();
            assertThat(logins.stream().map(l -> l.join().statusCode())).containsOnly(200);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?", Integer.class, accountId)).isEqualTo(5);
        }
    }

    @Test
    @DisplayName("[D-098] 쓰지 않으면 학습자는 14일, 관리자는 2시간에 401이고, 저절로 보낸 요청은 그 시간을 늘리지 않는다")
    void 쓰지_않으면_끝난다() throws Exception {
        assertIdle("LEARNER", Duration.ofDays(14));
        assertIdle("CONTENT_ADMIN", Duration.ofHours(2));
        assertIdle("OPS_ADMIN", Duration.ofHours(2));
    }

    private void assertIdle(String role, Duration idle) throws Exception {
        at(NOW);
        cookies.clear();
        send("GET", "/api/me");
        login(role);
        Instant used = NOW.plus(idle).minusMillis(1);
        at(used);
        assertThat(send("GET", "/api/me").statusCode()).isEqualTo(200);
        // 방금 쓴 것으로 늘었다. 저절로 보낸 요청은 통과하지만 더 늘리지 않는다
        at(used.plus(idle).minusMillis(1));
        assertThat(send("GET", "/api/me", "", "X-Background", "true").statusCode()).isEqualTo(200);
        at(used.plus(idle));
        assertThat(send("GET", "/api/me").statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("[D-098] 계정의 세션을 모두 끊으면 모든 기기가 401이고 다른 계정은 그대로다")
    void 모든_기기를_끊는다() throws Exception {
        List<Map<String, String>> devices = List.of(device(), device());
        loginSession.endAll(accountId + 1);
        assertThat(devices.stream().map(this::status)).containsOnly(200);
        loginSession.endAll(accountId);
        assertThat(devices.stream().map(this::status)).containsOnly(401);
    }

    @Test
    @DisplayName("[개발규칙 5장] 비밀번호를 바꾸면 지금 기기만 새 세션으로 남고, 이전 세션은 모두 401이다")
    void 비밀번호를_바꾸면_지금_기기만_남는다() throws Exception {
        Map<String, String> other = device();
        Map<String, String> before = new HashMap<>(device());

        assertThat(send("PUT", "/api/me/password").statusCode()).isEqualTo(200);

        assertThat(status(cookies)).isEqualTo(200);
        assertThat(cookies.get("SESSION")).isNotEqualTo(before.get("SESSION"));
        assertThat(List.of(status(before), status(other))).containsOnly(401);
    }

    private void at(Instant now) {
        Mockito.when(clock.instant()).thenReturn(now);
    }

    /** 같은 계정으로 새 기기에서 로그인하고 그 기기의 쿠키를 준다 */
    private Map<String, String> device() throws Exception {
        cookies = new HashMap<>();
        send("GET", "/api/me");
        login();
        return cookies;
    }

    private int status(Map<String, String> device) {
        cookies = device;
        try {
            return send("GET", "/api/me").statusCode();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName("[개발규칙 5장] 로그인하면 세션과 CSRF 토큰이 바뀌고 세션 쿠키는 HttpOnly, Secure, SameSite=Lax다")
    void 로그인하면_세션이_바뀐다() throws Exception {
        send("GET", "/api/me");
        login("LEARNER");
        String firstSession = cookies.get("SESSION");
        String firstToken = cookies.get("XSRF-TOKEN");

        HttpResponse<String> again = login("LEARNER");

        assertThat(cookies.get("SESSION")).isNotEqualTo(firstSession);
        assertThat(cookies.get("XSRF-TOKEN")).isNotEqualTo(firstToken);
        assertThat(again.headers().allValues("Set-Cookie")).filteredOn(c -> c.startsWith("SESSION")).singleElement().asString()
                .contains("HttpOnly", "Secure", "SameSite=Lax", "Max-Age=7776000");
        assertThat(send("GET", "/api/me").body()).startsWith("{\"accountId\":" + accountId + ",");

        cookies.put("SESSION", firstSession);
        assertThat(send("GET", "/api/me").statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("[개발규칙 5장] 로그아웃하면 세션이 끝나고, 받은 새 토큰으로 바로 다시 로그인할 수 있다")
    void 로그아웃하면_끝난다() throws Exception {
        send("GET", "/api/me");
        login("LEARNER");
        String session = cookies.get("SESSION");
        String token = cookies.get("XSRF-TOKEN");

        assertThat(send("POST", "/api/auth/logout").statusCode()).isEqualTo(204);
        assertThat(cookies.get("XSRF-TOKEN")).isNotEqualTo(token);

        cookies.put("SESSION", session);
        assertThat(send("GET", "/api/me").statusCode()).isEqualTo(401);
        assertThat(login("LEARNER").statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("[D-098] 로그아웃은 그 기기만 한다")
    void 다른_기기는_이어진다() throws Exception {
        Map<String, String> phone = device();
        Map<String, String> computer = new HashMap<>(device());
        send("POST", "/api/auth/logout");
        assertThat(status(computer)).isEqualTo(401);
        assertThat(status(phone)).isEqualTo(200);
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
        for (int i = 1; i < 10; i++) {   // 쓰지 않아 끝나지 않게 이어서 쓴다
            at(NOW.plus(max.dividedBy(10).multipliedBy(i)));
            assertThat(send("GET", "/api/me").statusCode()).isEqualTo(200);
        }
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
        for (Map.Entry<String, Integer> idle : Map.of("LEARNER", 1209600, "CONTENT_ADMIN", 7200, "OPS_ADMIN", 7200).entrySet()) {
            login(idle.getKey());
            assertThat(jdbc.queryForObject("SELECT MAX_INACTIVE_INTERVAL FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?", Integer.class, accountId))
                    .isEqualTo(idle.getValue());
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
    @DisplayName("[개발규칙 5장] IP를 지어내 바꿔도 로그인 제한을 피할 수 없고, 진짜 IP가 다르면 따로 센다")
    void 지어낸_IP로_제한을_피할_수_없다() throws Exception {
        send("GET", "/api/me");
        String wrong = credentials().replace("made-up-password", "wrong");
        for (int i = 1; i <= 5; i++) {
            assertThat(loginFrom("198.51.100." + i + ", 203.0.113.9, 10.0.0.5", wrong)).isEqualTo(i < 5 ? 401 : 429);
        }
        assertThat(loginFrom("198.51.100.1, 203.0.113.10, 10.0.0.5", credentials())).isEqualTo(200);
    }

    private int loginFrom(String forwardedFor, String body) throws Exception {
        return send("POST", "/api/auth/login", body, "Content-Type", "application/json", "X-Forwarded-For", forwardedFor).statusCode();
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
    @DisplayName("[API 1-6] 형식이 깨진 폼은 400번대다. 로그인하지 않고 보낼 수 있어 ERROR 로그도 5xx 메트릭도 남기지 않는다")
    void 깨진_폼은_서버_오류가_아니다(CapturedOutput output) throws Exception {
        long before = serverErrors();
        send("GET", "/api/me");
        String form = "application/x-www-form-urlencoded";
        HttpResponse<String> put = send("PUT", "/api/auth/password-resets", "email=%ZZ", "Content-Type", form);
        HttpResponse<String> post = send("POST", "/api/auth/login", "role=%ZZ", "Content-Type", form);
        cookies.clear();
        HttpResponse<String> withoutToken = send("POST", "/api/auth/login", "role=%ZZ", "Content-Type", form);

        assertThat(put.statusCode()).isBetween(400, 499);
        assertThat(List.of(post.statusCode(), withoutToken.statusCode())).containsOnly(400);
        assertThat(withoutToken.body()).isEqualTo(post.body()).contains("\"INVALID_INPUT\"");
        assertThat(output).doesNotContain("ERROR");
        assertThat(serverErrors()).isEqualTo(before);
    }

    @Test
    @DisplayName("[아키텍처 5장] 받다가 끊은 응답은 고칠 사람이 없어 로그를 남기지 않는다")
    void 받다가_끊은_응답은_로그에_없다(CapturedOutput output) throws Exception {
        device();
        int start = output.length();   // 앱이 켜질 때의 WARN은 세지 않는다
        try (Socket socket = new Socket("localhost", port)) {
            socket.setSoLinger(true, 0);   // 닫을 때 바로 끊는다
            socket.getOutputStream().write(("GET /api/me/analysis HTTP/1.1\r\nHost: localhost\r\nCookie: " + cookieHeader() + "\r\n\r\n").getBytes());
            socket.getInputStream().read();
        }
        // 서버가 쓰다가 실패한 것을 확인하고 나서 본다
        Awaitility.await().until(() -> metrics.find("http.server.requests").tags("uri", "/api/me/analysis", "exception", "IOException").timer() != null);

        assertThat(output.toString().substring(start)).doesNotContain("ERROR", "WARN");
    }

    /** 5xx 알람이 보는 메트릭 */
    private long serverErrors() {
        return metrics.find("http.server.requests").tag("outcome", "SERVER_ERROR").timers().stream().mapToLong(Timer::count).sum();
    }

    @Test
    @DisplayName("[D-083] 운영이 아니면 API 명세와 화면이 열린다")
    void 개발에서는_명세가_열린다() throws Exception {
        assertThat(send("GET", "/v3/api-docs").statusCode()).isEqualTo(200);
        assertThat(send("GET", "/swagger-ui/index.html").statusCode()).isEqualTo(200);
    }

    private void newAccount(String role) {
        email = TestRows.unique() + "@example.com";
        accountId = new TestRows(jdbc).account(email, passwords.hash("made-up-password"), role);
    }

    /** 그 역할의 계정을 새로 만들어 로그인한다 */
    private HttpResponse<String> login(String role) throws Exception {
        newAccount(role);
        return login();
    }

    private HttpResponse<String> login() throws Exception {
        return send("POST", "/api/auth/login", credentials(), "Content-Type", "application/json");
    }

    private String credentials() {
        return "{\"email\":\"%s\",\"password\":\"made-up-password\"}".formatted(email);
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
            request.header("Cookie", cookieHeader());
        }
        if (!method.equals("GET") && cookies.containsKey("XSRF-TOKEN")) {
            request.header("X-XSRF-TOKEN", cookies.get("XSRF-TOKEN"));
        }
        HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        response.headers().allValues("Set-Cookie").forEach(c -> {
            String[] pair = c.split(";")[0].split("=", 2);
            cookies.put(pair[0], pair[1]);
        });
        return response;
    }

    private String cookieHeader() {
        return String.join("; ", cookies.entrySet().stream().map(c -> c.getKey() + "=" + c.getValue()).toList());
    }

    /** 같은 DB로 다시 켠 앱. 다른 테스트의 가짜 API와 설정이 섞이지 않게 공통 코드와 계정만 찾는다 */
    @EnableAutoConfiguration
    @ComponentScan(basePackages = {"com.ready.toeic.global", "com.ready.toeic.account"}, excludeFilters = @ComponentScan.Filter(type = FilterType.REGEX, pattern = ".*Test(\\$.*|Config)?"))
    static class RestartedApp {
    }

    @RestController
    static class Api {

        private final LoginSession loginSession;

        Api(LoginSession loginSession) {
            this.loginSession = loginSession;
        }

        @PostMapping("/api/admin/words/import")
        void upload(@RequestParam MultipartFile file) {
        }

        @PutMapping("/api/me/password")
        void changePassword(@AuthenticationPrincipal Long accountId, HttpServletRequest request, HttpServletResponse response) {
            loginSession.endAll(accountId);
            loginSession.start(accountId, Role.LEARNER, request, response);
        }

        /** 받지 않으면 다 쓸 수 없는 크기다 (17MB) */
        @GetMapping("/api/me/analysis")
        List<String> big() {
            return Collections.nCopies(400_000, "0123456789012345678901234567890123456789");
        }

        @GetMapping("/api/me/plan")
        String ip(HttpServletRequest request) {
            return request.getRemoteAddr();
        }
    }
}
