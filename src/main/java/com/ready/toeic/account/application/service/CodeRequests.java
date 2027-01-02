package com.ready.toeic.account.application.service;

import com.ready.toeic.account.domain.CodePurpose;
import com.ready.toeic.global.SeoulDate;
import com.ready.toeic.global.error.TooManyAttemptsException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 인증번호는 이메일마다 1분에 1번, 하루 10번까지 보낸다. 가입과 재설정을 따로 센다 (개발규칙 5장, 시작 값).
 * shortcut: 메모리에 세므로 서버를 다시 켜면 처음부터 센다. 앱 서버가 두 대가 되면 DB로 옮긴다.
 */
@Component
class CodeRequests {

    static final int MAX_PER_DAY = 10;
    static final Duration INTERVAL = Duration.ofMinutes(1);

    private record Key(CodePurpose purpose, String email) {
    }

    private record State(LocalDate day, int count, Instant lastAt) {
    }

    private final Map<Key, State> states = new HashMap<>();
    private final Clock clock;

    CodeRequests(Clock clock) {
        this.clock = clock;
    }

    /**
     * 보내기 전에 먼저 센다. 나중에 세면 동시에 보낸 요청이 모두 통과한다. 넘으면 세지 않고 429를 던진다.
     *
     * @return 번호를 보내지 못했을 때 부르면 세지 않은 것이 된다. 그사이 같은 이메일의 요청은 1분 제한에 막혀 있다
     */
    synchronized Runnable begin(CodePurpose purpose, String email) {
        Instant now = clock.instant();
        LocalDate today = SeoulDate.today(clock);
        states.values().removeIf(s -> s.day.isBefore(today) && !now.isBefore(s.lastAt.plus(INTERVAL)));
        Key key = new Key(purpose, email);
        State before = states.get(key);
        int count = before == null || before.day.isBefore(today) ? 0 : before.count;
        if (count >= MAX_PER_DAY) {
            throw new TooManyAttemptsException(Duration.between(now, SeoulDate.startOf(today.plusDays(1))));
        }
        if (before != null && now.isBefore(before.lastAt.plus(INTERVAL))) {
            throw new TooManyAttemptsException(Duration.between(now, before.lastAt.plus(INTERVAL)));
        }
        states.put(key, new State(today, count + 1, now));
        return () -> restore(key, before);
    }

    private synchronized void restore(Key key, State before) {
        if (before == null) {
            states.remove(key);
        } else {
            states.put(key, before);
        }
    }
}
