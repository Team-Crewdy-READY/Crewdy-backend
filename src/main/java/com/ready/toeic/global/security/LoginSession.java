package com.ready.toeic.global.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.stereotype.Component;

/**
 * 로그인 상태를 만들고 끝낸다. 비밀번호를 확인한 뒤에만 부른다.
 * 세션에는 계정 번호와 로그인할 때의 역할만 둔다. 역할은 요청마다 지금 값과 견주고, 다르면 끊는다 (API명세서 1-8).
 * Controller는 {@code @AuthenticationPrincipal Long accountId}로 받는다.
 */
@Component
public class LoginSession {

    static final String EXPIRES_AT = "loginExpiresAt";

    private final HttpSessionSecurityContextRepository contexts = new HttpSessionSecurityContextRepository();
    private final CsrfTokenRepository csrfTokens;
    private final ObjectProvider<CurrentRole> currentRole;
    private final Clock clock;

    LoginSession(CsrfTokenRepository csrfTokens, ObjectProvider<CurrentRole> currentRole, Clock clock) {
        this.csrfTokens = csrfTokens;
        this.currentRole = currentRole;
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
                accountId, null, AuthorityUtils.createAuthorityList(authority(role))));
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        renewCsrfToken(request, response);
    }

    public void end(HttpServletRequest request, HttpServletResponse response) {
        invalidate(request);
        SecurityContextHolder.clearContext();
        renewCsrfToken(request, response);
    }

    /** 최장 시간이 지났거나, 역할이 바뀌었거나, 계정이 없어졌으면 끊는다 */
    void endIfStale(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null && session.getAttribute(EXPIRES_AT) instanceof Instant expiresAt
                && (!clock.instant().isBefore(expiresAt) || roleChanged(request))) {
            session.invalidate();
        }
    }

    private boolean roleChanged(HttpServletRequest request) {
        Authentication who = contexts.loadDeferredContext(request).get().getAuthentication();
        CurrentRole roles = currentRole.getIfAvailable();   // #171 전에는 구현이 없다. 확인할 수 없으면 끊는다
        Optional<Role> now = who == null || roles == null ? Optional.empty() : roles.find((Long) who.getPrincipal());
        return now.isEmpty() || who.getAuthorities().stream().noneMatch(a -> authority(now.get()).equals(a.getAuthority()));
    }

    private static String authority(Role role) {
        return "ROLE_" + role.name();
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
