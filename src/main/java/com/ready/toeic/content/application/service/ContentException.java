package com.ready.toeic.content.application.service;

import com.ready.toeic.global.error.BaseException;
import com.ready.toeic.global.error.CommonErrorCode;
import com.ready.toeic.global.error.ErrorBody;
import com.ready.toeic.global.error.ErrorCode;
import java.util.List;

class ContentException extends BaseException {

    ContentException(ErrorCode errorCode) {
        super(errorCode);
    }

    ContentException(List<ErrorBody.Field> fields) {
        super(CommonErrorCode.INVALID_INPUT, fields);
    }
}
