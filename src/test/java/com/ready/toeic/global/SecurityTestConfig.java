package com.ready.toeic.global;

import org.mockito.Mockito;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;

/** {@code @WebMvcTest}는 @Configuration과 @Component를 찾지 않아 공통 코드를 직접 넣는다 */
@TestConfiguration
@ComponentScan(basePackages = "com.ready.toeic.global", excludeFilters = @ComponentScan.Filter(
        type = org.springframework.context.annotation.FilterType.REGEX, pattern = ".*Test(\\$.*|Config)?"))
public class SecurityTestConfig {

    /** {@code @WebMvcTest}에는 DB가 없다. 세션 저장은 LoginSessionDbTest에서 실제 MySQL로 본다 */
    @Bean
    @SuppressWarnings("unchecked")
    FindByIndexNameSessionRepository<Session> sessions() {
        return Mockito.mock(FindByIndexNameSessionRepository.class);
    }
}
