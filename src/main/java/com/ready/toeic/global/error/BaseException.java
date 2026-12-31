package com.ready.toeic.global.error;

import java.util.List;

/** 기능의 예외는 이것을 상속해 ErrorCode를 담는다 (D-089). 예: {@link TooManyAttemptsException} */
public abstract class BaseException extends RuntimeException {

    private final transient ErrorCode errorCode;
    private final transient List<ErrorBody.Field> fields;

    protected BaseException(ErrorCode errorCode) {
        this(errorCode, List.of());
    }

    protected BaseException(ErrorCode errorCode, List<ErrorBody.Field> fields) {
        super(errorCode.name());
        this.errorCode = errorCode;
        this.fields = List.copyOf(fields);
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    public List<ErrorBody.Field> fields() {
        return fields;
    }
}
