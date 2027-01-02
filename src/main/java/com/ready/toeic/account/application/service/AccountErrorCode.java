package com.ready.toeic.account.application.service;

import com.ready.toeic.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

enum AccountErrorCode implements ErrorCode {

    INVALID_EMAIL_CODE(HttpStatus.BAD_REQUEST, "인증번호가 맞지 않아요."),
    EXPIRED_EMAIL_CODE(HttpStatus.BAD_REQUEST, "인증번호가 만료됐어요."),
    LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "이메일이나 비밀번호가 맞지 않아요."),
    EMAIL_TAKEN(HttpStatus.CONFLICT, "이미 가입한 이메일이에요."),
    MAIL_LIMIT_REACHED(HttpStatus.TOO_MANY_REQUESTS, "오늘은 메일을 더 보낼 수 없어요. 내일 다시 시도해 주세요.");

    private final HttpStatus status;
    private final String message;

    AccountErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String message() {
        return message;
    }
}
