package com.ready.toeic.account.application.service;

import com.ready.toeic.account.domain.CodePurpose;
import com.ready.toeic.account.domain.EmailAddress;
import com.ready.toeic.account.domain.entity.Account;
import com.ready.toeic.account.domain.entity.AccountRepository;
import com.ready.toeic.account.domain.entity.AiConsentLog;
import com.ready.toeic.account.domain.entity.AiConsentLogRepository;
import com.ready.toeic.account.domain.entity.EmailCode;
import com.ready.toeic.account.domain.entity.EmailCodeRepository;
import com.ready.toeic.global.SeoulDate;
import com.ready.toeic.global.error.ErrorBody;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SignupService {

    private final AccountRepository accounts;
    private final AiConsentLogRepository aiConsentLogs;
    private final EmailCodeRepository codes;
    private final EmailCodeService emailCodes;
    private final ConsentService consents;
    private final CommonPasswords commonPasswords;
    private final PasswordHasher passwords;
    private final TransactionTemplate transaction;
    private final Clock clock;

    SignupService(AccountRepository accounts, AiConsentLogRepository aiConsentLogs, EmailCodeRepository codes, EmailCodeService emailCodes,
            ConsentService consents, CommonPasswords commonPasswords, PasswordHasher passwords, TransactionTemplate transaction, Clock clock) {
        this.accounts = accounts;
        this.aiConsentLogs = aiConsentLogs;
        this.codes = codes;
        this.emailCodes = emailCodes;
        this.consents = consents;
        this.commonPasswords = commonPasswords;
        this.passwords = passwords;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** 만든 계정의 번호를 준다. 번호를 보기 전에 나머지 값을 모두 확인해, 거절해도 인증번호는 그대로 쓸 수 있다 (D-099) */
    public long signup(String name, String rawEmail, String password, String emailCode, String consentVersion, boolean aiConsent) {
        List<ErrorBody.Field> wrong = new ArrayList<>(consents.problems(consentVersion));
        wrong.addAll(commonPasswords.problems("password", password));
        if (!wrong.isEmpty()) {
            throw AccountException.invalid(wrong);
        }
        String email = EmailAddress.normalize(rawEmail);

        record Checked(EmailCode code, String passwordHash) {
        }
        Checked checked = passwords.limited(() ->
                new Checked(emailCodes.check(CodePurpose.SIGNUP, email, emailCode), passwords.encode(password)));

        return transaction.execute(status -> {
            boolean used = codes.consume(checked.code.getId(), checked.code.getCodeHash()) == 0;
            // 맞는 번호를 낸 사람에게만 알린다
            if (accounts.findByEmail(email).isPresent()) {
                throw new AccountException(AccountErrorCode.EMAIL_TAKEN);
            }
            if (used) {
                throw new AccountException(AccountErrorCode.INVALID_EMAIL_CODE);
            }
            Instant now = clock.instant();
            Account account = new Account(email, checked.passwordHash, name, consentVersion, now);
            account.markActive(SeoulDate.today(clock));
            long id = accounts.save(account).getId();
            if (account.changeAiConsent(aiConsent, now)) {
                aiConsentLogs.save(new AiConsentLog(id, true, consentVersion, now));
            }
            return id;
        });
    }
}
