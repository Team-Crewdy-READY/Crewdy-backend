package com.ready.toeic.global;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.ComponentScan;

/** {@code @WebMvcTest}는 @Configuration과 @Component를 찾지 않아 공통 코드를 직접 넣는다 */
@TestConfiguration
@ComponentScan(basePackages = "com.ready.toeic.global", excludeFilters = @ComponentScan.Filter(
        type = org.springframework.context.annotation.FilterType.REGEX, pattern = ".*Test(\\$.*|Config)?"))
public class SecurityTestConfig {
}
