package com.ready.toeic.account.application.service;

import com.ready.toeic.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

enum AccountErrorCode implements ErrorCode {

    LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "이메일이나 비밀번호가 맞지 않아요.");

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
