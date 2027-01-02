package com.ready.toeic.account.infrastructure.adapter;

import com.ready.toeic.account.application.port.AccountMailPort;
import com.ready.toeic.account.domain.CodePurpose;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** 개발 PC에서는 메일 대신 콘솔에 보인다. 로그로 남기면 Loki에도 가므로 바로 찍는다 */
@Profile("local")
@Component
class ConsoleMailAdapter implements AccountMailPort {

    @Override
    public void sendCode(String email, CodePurpose purpose, String code) {
        System.out.printf("[메일 %s] %s 인증번호 %s%n", purpose, email, code);
    }

    @Override
    public void sendAlreadySignedUp(String email) {
        System.out.printf("[메일 ALREADY_SIGNED_UP] %s 이미 가입했어요%n", email);
    }
}
