package com.ready.toeic.account.application.service;

import com.ready.toeic.account.domain.CodePurpose;
import com.ready.toeic.account.domain.EmailAddress;
import com.ready.toeic.account.domain.entity.Account;
import com.ready.toeic.account.domain.entity.AccountRepository;
import com.ready.toeic.account.domain.entity.EmailCode;
import com.ready.toeic.account.domain.entity.EmailCodeRepository;
import com.ready.toeic.global.error.ErrorBody;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PasswordResetService {

    private final AccountRepository accounts;
    private final EmailCodeRepository codes;
    private final EmailCodeService emailCodes;
    private final CommonPasswords commonPasswords;
    private final PasswordHasher passwords;
    private final LoginAttempts attempts;
    private final TransactionTemplate transaction;

    PasswordResetService(AccountRepository accounts, EmailCodeRepository codes, EmailCodeService emailCodes, CommonPasswords commonPasswords,
            PasswordHasher passwords, LoginAttempts attempts, TransactionTemplate transaction) {
        this.accounts = accounts;
        this.codes = codes;
        this.emailCodes = emailCodes;
        this.commonPasswords = commonPasswords;
        this.passwords = passwords;
        this.attempts = attempts;
        this.transaction = transaction;
    }

    /** 비밀번호를 바꾸고 로그인 막힘을 푼다 (D-098). 부른 쪽은 이어서 돌려받은 계정의 세션을 모두 끊는다. 비밀번호가 없던 계정도 정할 수 있다 (D-105) */
    public long reset(String rawEmail, String emailCode, String newPassword) {
        List<ErrorBody.Field> wrong = commonPasswords.problems("newPassword", newPassword);
        if (!wrong.isEmpty()) {
            throw AccountException.invalid(wrong);
        }
        String email = EmailAddress.normalize(rawEmail);

        record Checked(EmailCode code, String passwordHash) {
        }
        Checked checked = passwords.limited(() ->
                new Checked(emailCodes.check(CodePurpose.RESET, email, emailCode), passwords.encode(newPassword)));

        long id = transaction.execute(status -> {
            // 가입하지 않은 이메일에도 줄이 있다. 번호를 우연히 맞혀도 틀린 것과 똑같이 답한다
            Account account = emailCodes.findOwner(email).orElseThrow(() -> new AccountException(AccountErrorCode.INVALID_EMAIL_CODE));
            if (codes.consume(checked.code.getId(), checked.code.getCodeHash()) == 0) {
                throw new AccountException(AccountErrorCode.INVALID_EMAIL_CODE);
            }
            accounts.changePassword(account.getId(), checked.passwordHash);
            return account.getId();
        });
        attempts.forget(email);
        return id;
    }
}
