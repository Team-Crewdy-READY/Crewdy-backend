package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import java.io.IOException;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;

/** 빈 MySQL에서 앱이 켜지고, 관리 주소가 관리 포트에만 있는지 본다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "management.server.port=0")
@ExtendWith(OutputCaptureExtension.class)
class ApplicationDbTest {

    @LocalServerPort
    int port;

    @Autowired
    EntityManager entityManager;

    @LocalManagementPort
    int managementPort;

    @Test
    @DisplayName("[아키텍처 9-2] 앱 포트에는 켜짐만 알려 주는 /readyz와 /livez만 있고 Actuator는 없다")
    void 앱_포트에는_Actuator가_없다() throws Exception {
        assertThat(get(port, "/readyz").statusCode()).isEqualTo(200);
        assertThat(get(port, "/readyz").body()).isEqualTo("{\"status\":\"UP\"}");
        assertThat(get(port, "/livez").body()).isEqualTo("{\"status\":\"UP\"}");
        // 로그인하지 않고 부른 없는 주소는 401이다 (API명세서 1-8). 로그인하면 404인 것은 LoginSessionDbTest에 있다
        assertThat(get(port, "/actuator/health").statusCode()).isEqualTo(401);
        assertThat(get(port, "/actuator/prometheus").statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("[개발규칙 5장] 관리 포트는 상태와 메트릭만 연다")
    void 관리_포트는_상태와_메트릭만_연다() throws Exception {
        assertThat(get(managementPort, "/actuator/health").statusCode()).isEqualTo(200);
        assertThat(get(managementPort, "/actuator/prometheus").body()).contains("hikaricp_connections");
        // 열지 않은 것은 보안 필터가 먼저 401로 막는다. 열리면 200이 된다
        assertThat(get(managementPort, "/actuator/env").statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("[개발규칙 5장] Hibernate는 DB 오류의 글을 로그에 남기지 않는다")
    void DB_오류의_글은_로그에_없다(CapturedOutput output) {
        assertThatThrownBy(() -> entityManager.createNativeQuery("select 1 from no_such_table").getResultList()).hasStackTraceContaining("no_such_table");
        assertThat(output).doesNotContain("no_such_table");
    }

    @Test
    @DisplayName("[개발규칙 5장] 형식이 깨진 쿠키, 주소, 본문, 헤더의 값은 로그 문장에 남지 않는다")
    void 깨진_요청의_값은_로그에_없다(CapturedOutput output) throws Exception {
        // Tomcat은 처음 한 번만 INFO로 남긴다. 다른 테스트에서 깨진 값을 먼저 보내면 이 테스트가 놓친다
        raw("GET /readyz HTTP/1.1", "Cookie: JSESSIONID=fake-cookie\"x; a=b");
        raw("GET /readyz?email=fake-query%zz HTTP/1.1");
        raw("POST /login HTTP/1.1", "Content-Type: application/x-www-form-urlencoded", "Content-Length: 21", "", "password=fake-form%zz");
        raw("GET /readyz HTTP/1.1", "Bad Header: fake-header");
        // 예외의 글은 SafeStackTraceConverter가 뺀다. 여기서는 로그의 문장만 본다
        assertThat(output.toString().lines().filter(l -> l.matches("\\d{4}-.*"))).noneMatch(l -> l.contains("fake-"));
    }

    private void raw(String... lines) throws IOException {
        try (Socket socket = new Socket("localhost", port)) {
            boolean body = List.of(lines).contains("");
            String request = body ? String.join("\r\n", lines) : String.join("\r\n", lines) + "\r\n\r\n";
            socket.getOutputStream().write(request.replaceFirst("\r\n", "\r\nHost: localhost\r\nConnection: close\r\n").getBytes(StandardCharsets.US_ASCII));
            assertThat(new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8)).startsWith("HTTP/1.1 ");
        }
    }

    private static HttpResponse<String> get(int port, String path) throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
                    HttpResponse.BodyHandlers.ofString());
        }
    }
}
