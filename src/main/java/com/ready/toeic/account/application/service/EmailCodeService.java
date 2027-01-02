package com.ready.toeic.account.application.service;

import com.ready.toeic.account.application.port.AccountMailPort;
import com.ready.toeic.account.domain.CodePurpose;
import com.ready.toeic.account.domain.EmailAddress;
import com.ready.toeic.account.domain.entity.Account;
import com.ready.toeic.account.domain.entity.AccountRepository;
import com.ready.toeic.account.domain.entity.EmailCode;
import com.ready.toeic.account.domain.entity.EmailCodeRepository;
import com.ready.toeic.account.domain.entity.EmailSendCountRepository;
import com.ready.toeic.global.SeoulDate;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** 메일로 보내는 인증번호 (D01, D-094). 가입한 이메일인지에 따라 응답, 줄, 횟수가 달라지지 않는다 */
@Service
public class EmailCodeService {

    static final Duration VALID_FOR = Duration.ofMinutes(10);
    static final int MAX_TRIES = 5;

    private static final int MAX_SIGNUP_PER_DAY = 350;
    private static final int MAX_RESET_PER_DAY = 100;
    private static final int MAX_IP_PER_DAY = 100;
    private static final int WARN_OVER = 300;
    private static final String IP = "IP";
    /** 만료된 번호를 이만큼 더 둔다. 바로 지우면 맞는 번호를 늦게 넣은 사람에게 만료됐다고 알릴 수 없다 */
    private static final Duration KEEP_EXPIRED = Duration.ofHours(1);

    private static final Logger log = LoggerFactory.getLogger(EmailCodeService.class);

    private final SecureRandom random = new SecureRandom();
    private final AccountRepository accounts;
    private final EmailCodeRepository codes;
    private final EmailSendCountRepository sendCounts;
    private final ConsentService consents;
    private final CodeRequests requests;
    private final PasswordHasher passwords;
    private final AccountMailPort mail;
    private final TransactionTemplate transaction;
    private final Clock clock;

    EmailCodeService(AccountRepository accounts, EmailCodeRepository codes, EmailSendCountRepository sendCounts, ConsentService consents,
            CodeRequests requests, PasswordHasher passwords, AccountMailPort mail, TransactionTemplate transaction, Clock clock) {
        this.accounts = accounts;
        this.codes = codes;
        this.sendCounts = sendCounts;
        this.consents = consents;
        this.requests = requests;
        this.passwords = passwords;
        this.mail = mail;
        this.transaction = transaction;
        this.clock = clock;
    }

    public void sendForSignup(String rawEmail, String consentVersion, String ip) {
        consents.requireCurrent(consentVersion);
        String email = EmailAddress.normalize(rawEmail);
        String code = issue(CodePurpose.SIGNUP, email, ip);
        // 가입은 DB가 같게 보는 글자까지 막으므로 그것도 이미 가입한 것이다
        if (accounts.findByEmail(email).isPresent()) {
            mail.sendAlreadySignedUp(email);
        } else {
            mail.sendCode(email, CodePurpose.SIGNUP, code);
        }
    }

    public void sendForReset(String rawEmail, String ip) {
        String email = EmailAddress.normalize(rawEmail);
        String code = issue(CodePurpose.RESET, email, ip);
        if (findOwner(email).isPresent()) {
            mail.sendCode(email, CodePurpose.RESET, code);
        }
    }

    /** DB는 전각 글자 등도 같게 본다. 비슷한 주소로 남의 계정을 다시 정하지 못하게 글자까지 견준다 */
    Optional<Account> findOwner(String email) {
        return accounts.findByEmail(email).filter(a -> EmailAddress.normalize(a.getEmail()).equals(email));
    }

    /**
     * 번호가 맞는지 본다. 보기 전에 먼저 세어 바로 저장하므로 오류로 끝나거나 동시에 보내도 5번을 넘지 못한다.
     * {@link PasswordHasher#limited} 안에서, 트랜잭션 밖에서 부른다.
     */
    EmailCode check(CodePurpose purpose, String email, String code) {
        EmailCode found = codes.findByEmailAndPurpose(email, purpose)
                .filter(c -> c.getEmail().equals(email))
                .filter(c -> codes.countTry(c.getId(), c.getCodeHash(), MAX_TRIES) == 1)
                .orElse(null);
        if (!passwords.matches(code, found == null ? null : found.getCodeHash())) {
            throw new AccountException(AccountErrorCode.INVALID_EMAIL_CODE);
        }
        if (!clock.instant().isBefore(found.getExpiresAt())) {
            throw new AccountException(AccountErrorCode.EXPIRED_EMAIL_CODE);
        }
        return found;
    }

    /** 번호를 만들어 저장한다. 거절하거나 실패하면 아무 횟수에도 넣지 않는다 */
    private String issue(CodePurpose purpose, String email, String ip) {
        Runnable uncount = requests.begin(purpose, email);
        String code = "%06d".formatted(random.nextInt(1_000_000));
        try {
            passwords.limited(() -> {
                LocalDate today = SeoulDate.today(clock);
                sendCounts.addRow(today, purpose.name(), "");
                sendCounts.addRow(today, IP, ip);
                transaction.executeWithoutResult(status -> {
                    count(today, purpose, ip);
                    codes.replace(email, purpose.name(), passwords.encode(code), clock.instant().plus(VALID_FOR));
                });
                return null;
            });
        } catch (RuntimeException e) {
            uncount.run();
            throw e;
        }
        return code;
    }

    /** 종류의 줄과 IP의 줄을 늘 이 순서로 함께 올린다. 하나라도 한도에 닿았으면 예외로 둘 다 되돌린다 */
    private void count(LocalDate today, CodePurpose purpose, String ip) {
        increase(today, purpose.name(), "", purpose == CodePurpose.SIGNUP ? MAX_SIGNUP_PER_DAY : MAX_RESET_PER_DAY);
        increase(today, IP, ip, MAX_IP_PER_DAY);
        long total = sendCounts.total(today);
        if (total > WARN_OVER) {
            log.atWarn().addKeyValue("count", total).log("오늘 받은 메일 요청이 300번을 넘음");
        }
    }

    private void increase(LocalDate today, String kind, String ip, int max) {
        if (sendCounts.increase(today, kind, ip, max) == 0) {
            throw new AccountException(AccountErrorCode.MAIL_LIMIT_REACHED);
        }
    }

    /** 만료된 번호는 하루 안에, 지난 날의 수는 다음 날 안에 지운다 (개발규칙 5장) */
    @Scheduled(cron = "0 10 * * * *")
    void deleteOld() {
        codes.deleteExpired(clock.instant().minus(KEEP_EXPIRED));
        sendCounts.deleteBefore(SeoulDate.today(clock));
    }
}
