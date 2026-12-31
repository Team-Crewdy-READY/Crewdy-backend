package com.ready.toeic.account.application.service;

import com.ready.toeic.global.error.TooManyAttemptsException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * 로그인 실패를 이메일과 IP로 센다 (D-098, 시작 값). 5번 틀리면 1분, 풀린 뒤 또 5번 틀리면 3분 막는다.
 * shortcut: 메모리에 세므로 서버를 다시 켜면 처음부터 센다. 앱 서버가 두 대가 되면 DB로 옮긴다.
 */
@Component
class LoginAttempts {

    static final int MAX_FAILURES = 5;
    static final Duration FIRST_BLOCK = Duration.ofMinutes(1);
    static final Duration NEXT_BLOCK = Duration.ofMinutes(3);
    static final Duration FORGET_AFTER = Duration.ofMinutes(10);

    private record Key(String email, String ip) {
    }

    private record State(int failures, boolean blockedBefore, Instant blockedUntil, Instant lastFailedAt) {

        boolean isOld(Instant now) {
            return !now.isBefore(lastFailedAt.plus(FORGET_AFTER));
        }
    }

    private final Map<Key, State> states = new ConcurrentHashMap<>();
    private final Clock clock;

    LoginAttempts(Clock clock) {
        this.clock = clock;
    }

    /**
     * 비밀번호를 보기 전에 실패로 먼저 센다. 나중에 세면 동시에 보낸 요청이 모두 5번 안으로 들어온다.
     * 맞으면 {@link #succeed}가 지운다. 막혀 있으면 429를 던지고 시간을 늘리지 않는다.
     *
     * @return 이번에도 틀리면 막히는 시간. 5번째가 아니면 null
     */
    Duration begin(String email, String ip) {
        Instant now = clock.instant();
        states.values().removeIf(s -> s.isOld(now));
        State after = states.compute(new Key(email, ip), (key, before) -> {
            if (before == null) {
                return new State(1, false, null, now);
            }
            if (before.blockedUntil != null && now.isBefore(before.blockedUntil)) {
                throw new TooManyAttemptsException(Duration.between(now, before.blockedUntil));
            }
            int failures = before.failures % MAX_FAILURES + 1;
            boolean blocks = failures == MAX_FAILURES;
            return new State(failures, before.blockedBefore || blocks,
                    blocks ? now.plus(before.blockedBefore ? NEXT_BLOCK : FIRST_BLOCK) : null, now);
        });
        return after.blockedUntil == null ? null : Duration.between(now, after.blockedUntil);
    }

    void succeed(String email, String ip) {
        states.remove(new Key(email, ip));
    }
}
