package com.ready.toeic.global.security;

import static com.ready.toeic.global.security.Role.CONTENT_ADMIN;
import static com.ready.toeic.global.security.Role.LEARNER;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.ready.toeic.global.logging.RequestLogFilter;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.ServletRequestPathUtils;

@Configuration
class SecurityConfig {

    private static final AuthenticationTrustResolverImpl TRUST = new AuthenticationTrustResolverImpl();

    @Bean
    CsrfTokenRepository csrfTokenRepository() {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();   // 화면이 읽어 헤더에 넣는다
        repository.setCookieCustomizer(cookie -> cookie.secure(true).sameSite("Lax"));
        return repository;
    }

    /** API별 권한. 원본은 docs의 API명세서 1-8 표다. 새 API는 그 표와 여기에 함께 더한다. 없으면 막힌다. */
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, CsrfTokenRepository csrfTokens, LoginSession loginSession,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors,
            @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping apis) {
        return http
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()   // 오류 응답을 그리는 내부 이동
                        .requestMatchers(EndpointRequest.toAnyEndpoint()).permitAll()   // 관리 포트(8081)에만 있다
                        .requestMatchers(GET, "/readyz", "/livez").permitAll()
                        .requestMatchers(GET, "/swagger-ui.html", "/swagger-ui/**",
                                "/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml").permitAll()   // 운영에서는 꺼져 404다

                        .requestMatchers(GET, "/api/auth/consent").permitAll()
                        .requestMatchers(POST, "/api/auth/email-codes", "/api/auth/signup", "/api/auth/login", "/api/auth/password-resets").permitAll()
                        .requestMatchers(PUT, "/api/auth/password-resets").permitAll()

                        .requestMatchers(POST, "/api/auth/logout").authenticated()
                        .requestMatchers(GET, "/api/me").authenticated()
                        .requestMatchers(PUT, "/api/me/password").authenticated()

                        .requestMatchers(PUT, "/api/me/goal", "/api/me/ai-consent").hasRole(LEARNER.name())
                        .requestMatchers(DELETE, "/api/me").hasRole(LEARNER.name())
                        .requestMatchers(GET, "/api/me/plan", "/api/me/progress", "/api/me/analysis").hasRole(LEARNER.name())
                        .requestMatchers(POST, "/api/study/today", "/api/study/free", "/api/study/short-diagnosis", "/api/study/items/*/answer").hasRole(LEARNER.name())
                        .requestMatchers(GET, "/api/answers", "/api/answers/*").hasRole(LEARNER.name())
                        .requestMatchers(PUT, "/api/answers/*/cause").hasRole(LEARNER.name())
                        .requestMatchers(POST, "/api/answers/*/report").hasRole(LEARNER.name())
                        .requestMatchers(GET, "/api/reviews", "/api/reviews/today").hasRole(LEARNER.name())
                        .requestMatchers(POST, "/api/reviews/*/answer", "/api/reviews/*/early-practice").hasRole(LEARNER.name())
                        .requestMatchers(GET, "/api/words").hasRole(LEARNER.name())
                        .requestMatchers(POST, "/api/words/today", "/api/words/items/*/answer").hasRole(LEARNER.name())
                        .requestMatchers(GET, "/api/lessons/today", "/api/lessons/*").hasRole(LEARNER.name())

                        .requestMatchers(GET, "/api/admin/questions", "/api/admin/questions/*", "/api/admin/question-stock", "/api/admin/words",
                                "/api/admin/lessons", "/api/admin/question-reports").hasRole(CONTENT_ADMIN.name())
                        .requestMatchers(POST, "/api/admin/questions/import", "/api/admin/words/import", "/api/admin/lessons/import",
                                "/api/admin/question-reports/*/close").hasRole(CONTENT_ADMIN.name())
                        .requestMatchers(PATCH, "/api/admin/questions/*", "/api/admin/words/*", "/api/admin/lessons/*").hasRole(CONTENT_ADMIN.name())
                        .requestMatchers(PUT, "/api/admin/questions/*/explanation", "/api/admin/questions/*/replacement").hasRole(CONTENT_ADMIN.name())

                        .anyRequest().access((who, context) -> new AuthorizationDecision(
                                TRUST.isAuthenticated(who.get()) && !isApi(apis, context.getRequest()))))
                .csrf(csrf -> csrf.spa().csrfTokenRepository(csrfTokens))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((request, response, ex) -> errors.resolveException(request, response, null, ex))
                        .accessDeniedHandler((request, response, ex) -> errors.resolveException(request, response, null, ex)))
                // 두 필터는 Bean으로 만들지 않는다. Bean이면 Spring Boot가 보안 필터 밖에도 한 번 더 건다
                .addFilterBefore((request, response, chain) -> {
                    try {
                        loginSession.endIfStale((HttpServletRequest) request);   // 역할을 확인하지 못하면 통과시키지 않는다
                        chain.doFilter(request, response);
                    } catch (RuntimeException e) {   // 밖으로 나가면 400으로 답해도 메트릭은 5xx로 센다
                        errors.resolveException((HttpServletRequest) request, (HttpServletResponse) response, null, e);
                    }
                }, SecurityContextHolderFilter.class)
                .addFilterBefore((request, response, chain) -> {
                    putAccountId();
                    chain.doFilter(request, response);
                }, AuthorizationFilter.class)
                .requestCache(AbstractHttpConfigurer::disable)   // 켜 두면 로그인하지 않은 요청마다 세션이 생긴다
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)   // POST /api/auth/logout이 LoginSession.end를 부른다
                .build();
    }

    /** 만들었는데 권한표에 없는 API인가. 없는 주소와 틀린 메서드는 아니라고 답해 404와 405로 이어지게 한다 */
    private static boolean isApi(RequestMappingHandlerMapping apis, HttpServletRequest request) {
        try {
            ServletRequestPathUtils.parseAndCache(request);
            return apis.getHandler(request) != null;
        } catch (HttpRequestMethodNotSupportedException e) {
            return false;
        } catch (Exception e) {
            return true;   // 모르면 막는다
        }
    }

    private static void putAccountId() {
        Authentication who = SecurityContextHolder.getContext().getAuthentication();
        if (TRUST.isAuthenticated(who)) {
            RequestLogFilter.putAccountId(who.getName());
        }
    }
}
