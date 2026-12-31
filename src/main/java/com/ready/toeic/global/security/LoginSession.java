package com.ready.toeic.global.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Component;

/**
 * 로그인 상태를 만들고 끝낸다. 비밀번호를 확인한 뒤에만 부른다.
 * 세션에는 계정 번호와 로그인할 때의 역할만 둔다. 역할은 요청마다 지금 값과 견주고, 다르면 끊는다 (API명세서 1-8).
 * Controller는 {@code @AuthenticationPrincipal Long accountId}로 받는다.
 */
@Component
public class LoginSession {

    static final String EXPIRES_AT = "loginExpiresAt";
    static final String LAST_USED_AT = "loginLastUsedAt";

    /** 한 계정이 함께 쓰는 기기 수 (D-098) */
    private static final int MAX_SESSIONS = 5;

    private final HttpSessionSecurityContextRepository contexts = new HttpSessionSecurityContextRepository();
    private final CsrfTokenRepository csrfTokens;
    private final ObjectProvider<CurrentRole> currentRole;
    private final FindByIndexNameSessionRepository<? extends Session> sessions;
    private final Clock clock;

    LoginSession(CsrfTokenRepository csrfTokens, ObjectProvider<CurrentRole> currentRole,
            FindByIndexNameSessionRepository<? extends Session> sessions, Clock clock) {
        this.csrfTokens = csrfTokens;
        this.currentRole = currentRole;
        this.sessions = sessions;
        this.clock = clock;
    }

    /** 세션을 새로 만들고 CSRF 토큰을 바꾼다. 5개를 넘으면 가장 오래 쓰지 않은 것을 끊는다 */
    public void start(long accountId, Role role, HttpServletRequest request, HttpServletResponse response) {
        invalidate(request);
        HttpSession session = request.getSession(true);
        session.setMaxInactiveInterval((int) role.idle.toSeconds());
        Instant now = clock.instant();
        session.setAttribute(EXPIRES_AT, now.plus(role.max));
        session.setAttribute(LAST_USED_AT, now);

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                accountId, null, AuthorityUtils.createAuthorityList(authority(role))));
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        renewCsrfToken(request, response);
        endLeastRecentlyUsed(accountId);
    }

    public void end(HttpServletRequest request, HttpServletResponse response) {
        invalidate(request);
        SecurityContextHolder.clearContext();
        renewCsrfToken(request, response);
    }

    /**
     * 그 계정의 모든 기기를 끊는다. 비밀번호 재설정과 권한 변경에 쓴다. 비밀번호 변경은 이어서 {@link #start}를 불러 지금 기기만 남긴다.
     * 부른 쪽의 트랜잭션과 따로 저장되므로 바꾼 값이 커밋된 뒤에 부른다.
     */
    public void endAll(long accountId) {
        sessions.findByPrincipalName(Long.toString(accountId)).keySet().forEach(sessions::deleteById);
    }

    /** 오래 쓰지 않았거나, 최장 시간이 지났거나, 역할이 바뀌었거나, 계정이 없어졌으면 끊는다. 아니면 지금 쓴 것으로 적는다 */
    void endIfStale(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null || !(session.getAttribute(EXPIRES_AT) instanceof Instant expiresAt)
                || !(session.getAttribute(LAST_USED_AT) instanceof Instant lastUsedAt)) {
            return;
        }
        Instant now = clock.instant();
        Duration idle = Duration.ofSeconds(session.getMaxInactiveInterval());
        if (ended(expiresAt, lastUsedAt, idle, now) || roleChanged(request)) {
            session.invalidate();
        } else if (!"true".equals(request.getHeader("X-Background"))) {   // 화면이 저절로 보낸 요청은 쓴 것이 아니다 (API명세서 1-1)
            session.setAttribute(LAST_USED_AT, now);
            // 최장 시간이 지난 뒤에 세션의 줄이 오래 남지 않게 남은 시간까지만 둔다. 1초 미만은 올린다
            session.setMaxInactiveInterval((int) Math.min(idle.toSeconds(), Duration.between(now, expiresAt).toSeconds() + 1));
        }
    }

    private static boolean ended(Instant expiresAt, Instant lastUsedAt, Duration idle, Instant now) {
        return !now.isBefore(expiresAt) || !now.isBefore(lastUsedAt.plus(idle));
    }

    /** 이미 끝난 세션은 세지 않고 지운다. 새 세션을 저장한 뒤에 센다. 동시에 로그인해도 모두 같은 순서로 골라 5개가 남는다. 시각이 같으면 번호로 가른다 */
    private void endLeastRecentlyUsed(long accountId) {
        Instant now = clock.instant();
        Map<Boolean, List<Session>> byEnded = sessions.findByPrincipalName(Long.toString(accountId)).values().stream()
                .collect(Collectors.partitioningBy(s -> ended(s.getRequiredAttribute(EXPIRES_AT), s.getRequiredAttribute(LAST_USED_AT),
                        s.getMaxInactiveInterval(), now)));
        byEnded.get(true).forEach(s -> sessions.deleteById(s.getId()));
        byEnded.get(false).stream()
                .sorted(Comparator.comparing((Session s) -> s.<Instant>getRequiredAttribute(LAST_USED_AT)).thenComparing(Session::getId).reversed())
                .skip(MAX_SESSIONS)
                .forEach(s -> sessions.deleteById(s.getId()));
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
