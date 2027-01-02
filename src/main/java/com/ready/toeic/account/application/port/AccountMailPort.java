package com.ready.toeic.account.application.port;

import com.ready.toeic.account.domain.CodePurpose;
import org.springframework.scheduling.annotation.Async;

/**
 * 계정의 메일. 실제 발송은 docs#180에서 잇는다.
 * 모두 응답과 따로 보낸다. 기다리면 걸린 시간으로 가입한 이메일인지 드러나고, 메일이 실패하면 응답도 달라진다 (D01).
 * 구현은 이메일과 인증번호를 로그나 예외의 글에 넣지 않는다.
 */
@Async
public interface AccountMailPort {

    void sendCode(String email, CodePurpose purpose, String code);

    /** 이미 가입한 이메일로 가입 번호를 청했다. 번호 없이 "이미 가입했어요"라고 알린다 */
    void sendAlreadySignedUp(String email);
}
