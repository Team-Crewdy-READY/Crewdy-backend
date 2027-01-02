package com.ready.toeic.account.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ready.toeic.account.domain.entity.Account;
import com.ready.toeic.account.domain.entity.AccountRepository;
import com.ready.toeic.global.error.TooManyAttemptsException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mockito.Mockito;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;

/** HTTP로는 만들기 어려운 것만 본다. 나머지는 AccountApiDbTest에 있다 */
@Timeout(30)
class LoginServiceTest {

    static final String EMAIL = "learner@example.com";
    static final String IP = "203.0.113.9";

    final AccountRepository accounts = Mockito.mock(AccountRepository.class);
    final PasswordEncoder encoder = Mockito.mock(PasswordEncoder.class);
    final Account account = Mockito.mock(Account.class);
    final Clock clock = Clock.fixed(Instant.parse("2027-01-13T00:00:00Z"), ZoneOffset.UTC);
    PasswordHasher passwords;
    LoginService logins;

    @BeforeEach
    void setUp() {
        Mockito.when(encoder.encode(Mockito.any())).thenReturn("nobody-hash");
        Mockito.when(encoder.matches("right", "hash")).thenReturn(true);
        Mockito.when(account.getId()).thenReturn(12L);
        Mockito.when(account.getEmail()).thenReturn(EMAIL);
        Mockito.when(account.getPasswordHash()).thenReturn("hash");
        Mockito.when(accounts.findByEmail(EMAIL)).thenReturn(Optional.of(account));
        passwords = new PasswordHasher(encoder, Duration.ofMillis(50));
        logins = new LoginService(accounts, passwords, new LoginAttempts(clock), clock);
    }

    @Test
    @DisplayName("[D01] 계정이 없거나 비밀번호가 없는 계정이어도 비밀번호를 계산한다")
    void 없어도_계산한다() {
        Mockito.when(account.getPasswordHash()).thenReturn(null);
        assertThatThrownBy(() -> logins.login(EMAIL, "made-up", IP)).isInstanceOf(AccountException.class);
        assertThatThrownBy(() -> logins.login("nobody@example.com", "made-up", IP)).isInstanceOf(AccountException.class);
        Mockito.verify(encoder, Mockito.times(2)).matches("made-up", "nobody-hash");
    }

    @Test
    @DisplayName("[D-098] DB 오류는 틀린 것으로 세지 않는다")
    void DB_오류는_세지_않는다() {
        Mockito.when(accounts.findByEmail(EMAIL)).thenThrow(new DataAccessResourceFailureException("끊김"));
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> logins.login(EMAIL, "right", IP)).isInstanceOf(DataAccessResourceFailureException.class);
        }
        Mockito.doReturn(Optional.of(account)).when(accounts).findByEmail(EMAIL);
        assertThat(logins.login(EMAIL, "right", IP).accountId()).isEqualTo(12);
    }

    @Test
    @DisplayName("[docs#171] 차례가 오지 않아 429를 받은 것은 틀린 것으로 세지 않는다")
    void 몰려서_막힌_것은_세지_않는다() throws Exception {
        try (PasswordHasherTest.Busy busy = new PasswordHasherTest.Busy(passwords, PasswordHasher.MAX_CONCURRENT)) {
            busy.working.await();
            for (int i = 0; i < 5; i++) {
                assertThatThrownBy(() -> logins.login(EMAIL, "right", IP)).isInstanceOf(TooManyAttemptsException.class);
            }
        }
        assertThat(logins.login(EMAIL, "right", IP).accountId()).isEqualTo(12);
    }

    @Test
    @DisplayName("[개발규칙 5장] 한 IP에서 100번을 넘으면 비밀번호를 계산하지 않는다")
    void IP로_막히면_계산하지_않는다() {
        for (int i = 0; i < 100; i++) {
            logins.login(EMAIL, "right", IP);
        }
        assertThatThrownBy(() -> logins.login(EMAIL, "right", IP)).isInstanceOf(TooManyAttemptsException.class);
        Mockito.verify(encoder, Mockito.times(100)).matches("right", "hash");
    }
}
