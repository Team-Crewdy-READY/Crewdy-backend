package com.ready.toeic.account.infrastructure.adapter;

import com.ready.toeic.account.application.port.AccountMailPort;
import com.ready.toeic.account.domain.CodePurpose;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** shortcut: 메일을 보내지 않고 경고만 남긴다. 그동안 서버에서는 가입할 수 없다. docs#180에서 실제 발송으로 바꾼다 */
@Profile("!local")
@Component
class UnsentMailAdapter implements AccountMailPort {

    private static final Logger log = LoggerFactory.getLogger(UnsentMailAdapter.class);

    @Override
    public void sendCode(String email, CodePurpose purpose, String code) {
        warn();
    }

    @Override
    public void sendAlreadySignedUp(String email) {
        warn();
    }

    private static void warn() {
        log.warn("메일 발송이 아직 없어 보내지 않음");
    }
}
