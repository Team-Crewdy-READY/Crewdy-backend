package com.ready.toeic.global.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class AsyncLogConfigTest {

    @AfterEach
    void clear() {
        MDC.clear();
    }

    @Test
    @DisplayName("[아키텍처 5장] 작업에는 부른 쪽의 요청 번호가 있고, 끝나면 그 스레드에 남지 않는다")
    void 끝나면_요청_번호를_지운다() {
        List<String> seen = new ArrayList<>();
        MDC.put("requestId", "request-1");
        Runnable task = new AsyncLogConfig().mdcTaskDecorator().decorate(() -> seen.add(MDC.get("requestId")));
        MDC.clear();

        task.run();

        assertThat(seen).containsExactly("request-1");
        assertThat(MDC.get("requestId")).isNull();
    }
}
