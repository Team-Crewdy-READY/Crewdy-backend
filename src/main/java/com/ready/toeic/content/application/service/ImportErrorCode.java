package com.ready.toeic.content.application.service;

import com.ready.toeic.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 등록 파일이 틀렸을 때의 글이 따로 있다 (API명세서 1-7) */
enum ImportErrorCode implements ErrorCode {
    INVALID_INPUT;

    @Override
    public HttpStatus status() {
        return HttpStatus.BAD_REQUEST;
    }

    @Override
    public String message() {
        return "틀린 줄이 있어 하나도 등록하지 않았어요.";
    }
}
