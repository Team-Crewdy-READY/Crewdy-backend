package com.ready.toeic.global;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** "지금"은 이 Clock에서만 얻는다 (개발규칙 1-5). 저장은 UTC이고, 하루는 쓰는 곳에서 Asia/Seoul로 바꿔 정한다. */
@Configuration
class ClockConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
