package com.ready.toeic.global.logging;

import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.Async;

/** {@link LokiLogTest}가 따로 켜는 작은 앱. 로그 설정은 JVM 전체에 걸려 다른 테스트와 섞이면 안 된다. */
class LokiLogApp {

    private static final Logger log = LoggerFactory.getLogger(LokiLogApp.class);

    public static void main(String[] args) throws InterruptedException {
        try (var app = new SpringApplicationBuilder(Config.class).web(WebApplicationType.NONE).run(args)) {
            MDC.put("requestId", "request-1");
            MDC.put("accountId", "12");
            MDC.put("email", "learner@example.com");
            log.atInfo().addKeyValue("event", LogEvent.STUDY_STARTED).addKeyValue("count", 20).log("학습을 시작함");
            log.warn("첫 줄\n{\"message\":\"지어낸 줄\"}");
            log.error("처리하지 못한 오류", failure());
            Worker worker = app.getBean(Worker.class);
            worker.work("비동기 작업").join();
            MDC.clear();
            worker.work("다음 작업").join();

            long started = System.nanoTime();
            for (int i = 0; i < 1000; i++) {
                log.info("많은 로그");
            }
            System.out.println("appendMs=" + (System.nanoTime() - started) / 1_000_000);
            // 끌 때 남은 로그를 기다리지 않으니 보낼 시간을 준다. 조금씩 이어지는 로그는 작은 묶음을 많이 만든다
            for (int i = 0; i < 50; i++) {
                log.info("이어지는 로그");
                Thread.sleep(100);
            }
        }
    }

    private static Exception failure() {
        return new IllegalStateException("learner@example.com", new IllegalArgumentException("정답은 B"));
    }

    @Import({AsyncLogConfig.class, Worker.class})
    @ImportAutoConfiguration(TaskExecutionAutoConfiguration.class)
    static class Config {
    }

    static class Worker {
        @Async
        public CompletableFuture<Void> work(String message) {
            log.info(message);
            return CompletableFuture.completedFuture(null);
        }
    }
}
