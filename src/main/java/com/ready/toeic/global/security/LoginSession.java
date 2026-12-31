package com.ready.toeic.global.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.time.Instant;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.stereotype.Component;

/**
 * 로그인 상태를 만들고 끝낸다. 비밀번호를 확인한 뒤에만 부른다.
 * 세션에는 계정 번호와 역할만 둔다. Controller는 {@code @AuthenticationPrincipal Long accountId}로 받는다.
 */
@Component
public class LoginSession {

    static final String EXPIRES_AT = "loginExpiresAt";

    private final HttpSessionSecurityContextRepository contexts = new HttpSessionSecurityContextRepository();
    private final CsrfTokenRepository csrfTokens;
    private final Clock clock;

    LoginSession(CsrfTokenRepository csrfTokens, Clock clock) {
        this.csrfTokens = csrfTokens;
        this.clock = clock;
    }

    /** 세션을 새로 만들고 CSRF 토큰을 바꾼다 */
    public void start(long accountId, Role role, HttpServletRequest request, HttpServletResponse response) {
        invalidate(request);
        HttpSession session = request.getSession(true);
        session.setMaxInactiveInterval((int) role.idle.toSeconds());
        session.setAttribute(EXPIRES_AT, clock.instant().plus(role.max));

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                accountId, null, AuthorityUtils.createAuthorityList("ROLE_" + role.name())));
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        renewCsrfToken(request, response);
    }

    public void end(HttpServletRequest request, HttpServletResponse response) {
        invalidate(request);
        SecurityContextHolder.clearContext();
        renewCsrfToken(request, response);
    }

    /** 최장 시간이 지났으면 끊는다 */
    void endIfExpired(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null && session.getAttribute(EXPIRES_AT) instanceof Instant expiresAt && !clock.instant().isBefore(expiresAt)) {
            session.invalidate();
        }
    }

    private static void invalidate(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

    private void renewCsrfToken(HttpServletRequest request, HttpServletResponse response) {
        csrfTokens.saveToken(csrfTokens.generateToken(request), request, response);
    }
}
