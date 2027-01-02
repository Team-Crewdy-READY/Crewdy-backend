package com.ready.toeic.account.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ready.toeic.account.domain.CodePurpose;
import com.ready.toeic.global.error.TooManyAttemptsException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class CodeRequestsTest {

    static final String EMAIL = "learner@example.com";

    final Clock clock = Mockito.mock(Clock.class);
    final CodeRequests requests = new CodeRequests(clock);
    /** KST로 2027-01-13 23:59:30 */
    Instant now = Instant.parse("2027-01-13T14:59:30Z");

    @BeforeEach
    void setUp() {
        after(Duration.ZERO);
    }

    @Test
    @DisplayName("[개발규칙 5장] 날이 바뀌어도 1분은 기다린다")
    void 자정을_넘겨도_1분을_기다린다() {
        begin();
        after(Duration.ofSeconds(31));
        assertBlocked();
        after(Duration.ofSeconds(29));
        begin();
    }

    @Test
    @DisplayName("[개발규칙 5장] 10번을 채웠으면 KST 자정까지 막고, 자정이 지나면 처음부터 센다")
    void 하루에_10번까지다() {
        now = Instant.parse("2027-01-13T14:00:00Z");
        for (int i = 0; i < 10; i++) {
            after(Duration.ofMinutes(1));
            begin();
        }
        now = Instant.parse("2027-01-13T14:59:59.999Z");
        after(Duration.ZERO);
        assertBlocked();
        after(Duration.ofMillis(1));
        for (int i = 0; i < 10; i++) {
            begin();
            after(Duration.ofMinutes(1));
        }
        assertBlocked();
    }

    @Test
    @DisplayName("[D-094] 보내지 못해 되돌리면 1분과 하루 10번 모두 세지 않은 것이 된다")
    void 되돌린다() {
        now = Instant.parse("2027-01-13T00:00:00Z");
        after(Duration.ZERO);
        for (int i = 0; i < 20; i++) {
            begin().run();
        }
        for (int i = 0; i < 9; i++) {
            begin();
            after(Duration.ofMinutes(1));
        }
        begin().run();
        begin();
        after(Duration.ofMinutes(1));
        assertBlocked();
    }

    @Test
    @DisplayName("[개발규칙 5장] 이메일과 쓰임마다 따로 센다")
    void 따로_센다() {
        begin();
        requests.begin(CodePurpose.RESET, EMAIL);
        requests.begin(CodePurpose.SIGNUP, "other@example.com");
        assertBlocked();
    }

    @Test
    @DisplayName("[개발규칙 5장] 동시에 30번 청해도 한 번만 보낸다")
    void 동시에_청해도_한_번이다() throws Exception {
        int passed = 0;
        try (ExecutorService pool = Executors.newFixedThreadPool(30)) {
            for (Future<Runnable> result : pool.invokeAll(Collections.nCopies(30, (Callable<Runnable>) this::begin))) {
                try {
                    result.get();
                    passed++;
                } catch (ExecutionException e) {
                    assertThat(e.getCause()).isInstanceOf(TooManyAttemptsException.class);
                }
            }
        }
        assertThat(passed).isEqualTo(1);
    }

    private Runnable begin() {
        return requests.begin(CodePurpose.SIGNUP, EMAIL);
    }

    private void assertBlocked() {
        assertThatThrownBy(this::begin).isInstanceOf(TooManyAttemptsException.class);
    }

    private void after(Duration time) {
        now = now.plus(time);
        Mockito.when(clock.instant()).thenReturn(now);
    }
}
