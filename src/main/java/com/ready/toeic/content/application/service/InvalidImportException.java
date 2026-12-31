package com.ready.toeic.content.application.service;

import com.ready.toeic.global.error.BaseException;
import com.ready.toeic.global.error.ErrorBody;
import java.util.List;
import java.util.Optional;

/** 등록 파일이 틀림. 안내에는 줄 번호와 칸 이름만 넣고 파일에 적힌 값은 넣지 않는다 (docs#172) */
class InvalidImportException extends BaseException {

    InvalidImportException(List<ErrorBody.Field> fields) {
        super(ImportErrorCode.INVALID_INPUT, fields);
    }

    /** 줄이 아니라 파일 전체가 틀림 */
    static InvalidImportException file(String message) {
        return new InvalidImportException(List.of(new ErrorBody.Field(Optional.empty(), "file", message)));
    }
}
