package com.ready.toeic.global.logging;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 앱을 따로 켜서 Loki로 실제로 나가는 요청을 본다. */
class LokiLogTest {

    private static final JsonMapper JSON = new JsonMapper();

    @Test
    @DisplayName("[아키텍처 5장] 라벨은 셋뿐이고 요청 번호, event, 비동기 작업의 번호가 JSON에 있으며 예외의 글은 없다")
    void 로그를_JSON으로_보낸다() throws Exception {
        Queue<String> received = new ConcurrentLinkedQueue<>();
        HttpServer loki = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        loki.createContext("/loki/api/v1/push", exchange -> {
            received.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        loki.start();
        try {
            run("LOKI_URL=http://localhost:" + loki.getAddress().getPort());
        } finally {
            loki.stop(0);
        }

        List<JsonNode> logs = new ArrayList<>();
        for (String body : received) {
            for (JsonNode stream : JSON.readTree(body).get("streams")) {
                JsonNode labels = stream.get("stream");
                assertThat(labels.propertyNames()).containsExactlyInAnyOrder("app", "instance", "level");
                assertThat(labels.get("app").asString()).isEqualTo("toeic");
                assertThat(labels.get("instance").asString()).isNotBlank().isNotEqualTo("toeic");
                for (JsonNode line : stream.get("values")) {
                    JsonNode log = JSON.readTree(line.get(1).asString());
                    assertThat(labels.get("level").asString()).isEqualTo(log.get("level").asString());
                    logs.add(log);
                }
            }
        }

        JsonNode event = find(logs, "학습을 시작함");
        assertThat(event.get("event").asString()).isEqualTo("STUDY_STARTED");
        assertThat(event.get("count").asInt()).isEqualTo(20);
        assertThat(event.get("requestId").asString()).isEqualTo("request-1");
        assertThat(event.get("accountId").asString()).isEqualTo("12");

        JsonNode async = find(logs, "비동기 작업");
        assertThat(async.get("requestId").asString()).isEqualTo("request-1");
        assertThat(async.get("thread_name").asString()).isNotEqualTo(event.get("thread_name").asString());
        assertThat(find(logs, "다음 작업").has("requestId")).isFalse();

        // 줄바꿈을 넣어도 한 줄이다
        find(logs, "첫 줄\n{\"message\":\"지어낸 줄\"}");
        assertThat(logs).noneMatch(l -> l.get("message").asString().equals("지어낸 줄"));

        assertThat(find(logs, "처리하지 못한 오류").get("stack_trace").asString())
                .contains("java.lang.IllegalStateException", "Caused by: java.lang.IllegalArgumentException", "LokiLogApp.failure", "LokiLogApp.main");
        assertThat(String.join("", received)).doesNotContain("learner@example.com", "정답은 B");
    }

    @Test
    @DisplayName("[아키텍처 1장] Loki가 답하지 않아도 로그를 남기는 쪽이 기다리지 않고 앱이 제때 꺼진다")
    void Loki가_답하지_않아도_멈추지_않는다() throws Exception {
        String output;
        // 연결은 되지만 답하지 않는다. 꺼져 있어 바로 거절되는 것보다 오래 걸린다
        try (ServerSocket silent = new ServerSocket(0, 50, InetAddress.getLoopbackAddress())) {
            output = run("LOKI_URL=http://localhost:" + silent.getLocalPort());
        }
        assertThat(output).contains("Error while sending Batch");
        assertThat(Integer.parseInt(output.replaceAll("(?s).*appendMs=(\\d+).*", "$1"))).isLessThan(1000);
    }

    @Test
    @DisplayName("[개발규칙 5장] 서버의 콘솔에는 예외의 글과 문장의 줄바꿈이 없고, LOKI_URL이 비어 있으면 보내지 않는다")
    void 서버의_콘솔에는_예외의_글이_없다() throws Exception {
        for (String profile : List.of("demo", "prod")) {
            assertThat(run("LOKI_URL=", "spring.profiles.active=" + profile)).as(profile)
                    .contains("java.lang.IllegalStateException", "LokiLogApp.main", "[request-1 12]", "첫 줄 {\"message\"")
                    .doesNotContain("learner@example.com", "정답은 B", "Loki4j", "Error while sending");
        }
        assertThat(run("LOKI_URL=")).contains("정답은 B");
    }

    private static JsonNode find(List<JsonNode> logs, String message) {
        return logs.stream().filter(l -> l.get("message").asString().equals(message)).findFirst()
                .orElseThrow(() -> new AssertionError(message + " 로그가 없음: " + logs));
    }

    /** 앱을 켜고 꺼질 때까지 기다린다. docker stop이 기다리는 30초보다 짧아야 한다 */
    private static String run(String... properties) throws Exception {
        List<String> command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", LokiLogApp.class.getName(),
                "--spring.task.execution.pool.core-size=1"));
        Stream.of(properties).map(p -> "--" + p).forEach(command::add);
        ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
        builder.environment().put("CLASSPATH", System.getProperty("java.class.path"));
        Path log = Files.createTempFile("loki-log-test", ".log");
        try {
            Process process = builder.redirectOutput(log.toFile()).start();
            boolean ended = process.waitFor(Duration.ofSeconds(30).toMillis(), TimeUnit.MILLISECONDS);
            if (!ended) {
                process.destroyForcibly().waitFor();
            }
            String output = Files.readString(log);
            assertThat(ended).as("30초 안에 꺼짐\n%s", output).isTrue();
            assertThat(process.exitValue()).as(output).isZero();
            return output;
        } finally {
            Files.deleteIfExists(log);
        }
    }
}
