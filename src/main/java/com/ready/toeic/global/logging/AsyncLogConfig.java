package com.ready.toeic.global.logging;

import java.util.Map;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;
import org.springframework.scheduling.annotation.EnableAsync;

/** {@code @Async}로 스레드가 바뀌어도 요청 번호가 이어지게 한다 (아키텍처 5장). */
@Configuration(proxyBeanMethods = false)
@EnableAsync
class AsyncLogConfig {

    @Bean
    TaskDecorator mdcTaskDecorator() {
        return task -> {
            Map<String, String> caller = MDC.getCopyOfContextMap();
            return () -> {
                Map<String, String> before = MDC.getCopyOfContextMap();
                set(caller);
                try {
                    task.run();
                } finally {
                    set(before);   // 스레드를 다시 쓰는 다음 일에 남기지 않는다
                }
            };
        };
    }

    private static void set(Map<String, String> values) {
        if (values == null) {
            MDC.clear();
        } else {
            MDC.setContextMap(values);
        }
    }
}
