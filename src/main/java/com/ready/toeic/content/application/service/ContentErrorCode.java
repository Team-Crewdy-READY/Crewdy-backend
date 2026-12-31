package com.ready.toeic.content.application.service;

import com.ready.toeic.global.error.ErrorCode;
import org.springframework.http.HttpStatus;

/** 단어와 개념 자료에도 쓴다 (API명세서 8장) */
enum ContentErrorCode implements ErrorCode {
    INVALID_QUESTION_STATUS;

    @Override
    public HttpStatus status() {
        return HttpStatus.CONFLICT;
    }

    @Override
    public String message() {
        return "지금 상태에서는 바꿀 수 없어요.";
    }
}
