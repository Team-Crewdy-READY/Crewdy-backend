package com.ready.toeic.global.error;

import java.util.List;

/** 오류 응답의 모양 (API명세서 1-6). fields는 400에서만 채운다. */
public record ErrorBody(String code, String message, List<Field> fields) {

    public record Field(String name, String message) {
    }

    static ErrorBody of(ErrorCode code, List<Field> fields) {
        return new ErrorBody(code.name(), code.message(), fields);
    }
}
