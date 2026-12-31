package com.ready.toeic.global.error;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.Optional;

/** 오류 응답의 모양 (API명세서 1-6). fields는 400에서만 채운다. */
public record ErrorBody(String code, String message, List<Field> fields) {

    /** @param row 등록 파일의 오류에만 있다 (API명세서 1-7). 다른 오류는 null이라 칸이 나가지 않고, 파일 전체의 오류는 빈 값이라 null로 나간다 */
    public record Field(@JsonInclude(JsonInclude.Include.NON_NULL) Optional<Integer> row, String name, String message) {

        public Field(String name, String message) {
            this(null, name, message);
        }
    }

    static ErrorBody of(ErrorCode code, List<Field> fields) {
        return new ErrorBody(code.name(), code.message(), fields);
    }
}
