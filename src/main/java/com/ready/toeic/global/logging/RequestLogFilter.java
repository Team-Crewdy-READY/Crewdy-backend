package com.ready.toeic.global.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** 요청 번호를 만들어 로그와 응답 헤더에 넣는다 (아키텍처 5장). 화면이 보낸 번호는 쓰지 않는다. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLogFilter extends OncePerRequestFilter {

    private static final String REQUEST_ID = "requestId";
    private static final String ACCOUNT_ID = "accountId";

    /** 요청이 끝나면 이 필터가 지운다 */
    public static void putAccountId(String accountId) {
        MDC.put(ACCOUNT_ID, accountId);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // 오류 응답을 그리려고 다시 들어온 요청은 처음 번호를 쓴다
        String id = request.getAttribute(REQUEST_ID) instanceof String first ? first : UUID.randomUUID().toString();
        request.setAttribute(REQUEST_ID, id);
        response.setHeader("X-Request-Id", id);
        MDC.put(REQUEST_ID, id);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(REQUEST_ID);
            MDC.remove(ACCOUNT_ID);
        }
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }
}
