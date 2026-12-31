package com.ready.toeic.account.application.service;

import com.ready.toeic.account.domain.EmailAddress;
import com.ready.toeic.account.domain.entity.Account;
import com.ready.toeic.account.domain.entity.AccountRepository;
import com.ready.toeic.global.SeoulDate;
import com.ready.toeic.global.error.TooManyAttemptsException;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class LoginService {

    private static final Logger log = LoggerFactory.getLogger(LoginService.class);

    private final AccountRepository accounts;
    private final PasswordHasher passwords;
    private final LoginAttempts attempts;
    private final Clock clock;

    LoginService(AccountRepository accounts, PasswordHasher passwords, LoginAttempts attempts, Clock clock) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.attempts = attempts;
        this.clock = clock;
    }

    /** 맞으면 계정 번호를 준다. 비밀번호를 계산하는 동안 DB 연결을 잡지 않게 트랜잭션을 걸지 않는다 */
    public long login(String rawEmail, String password, String ip) {
        String email = EmailAddress.normalize(rawEmail);
        Duration block = attempts.begin(email, ip);
        // DB는 전각 글자 등도 같게 보아 다른 글자로도 계정을 찾는다. 그러면 글자를 바꿔 가며 실패 횟수를 피할 수 있어 한 번 더 견준다
        Account account = accounts.findByEmail(email).filter(a -> EmailAddress.normalize(a.getEmail()).equals(email)).orElse(null);
        if (!passwords.matches(password, account == null ? null : account.getPasswordHash())) {
            if (block == null) {
                throw new AccountException(AccountErrorCode.LOGIN_FAILED);
            }
            log.warn("로그인 실패가 반복돼 {}초 막음", block.toSeconds());
            throw new TooManyAttemptsException(block);
        }
        attempts.succeed(email, ip);
        accounts.markActive(account.getId(), SeoulDate.today(clock));
        return account.getId();
    }
}
