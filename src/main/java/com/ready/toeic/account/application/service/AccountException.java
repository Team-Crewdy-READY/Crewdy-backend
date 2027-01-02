package com.ready.toeic.account.application.service;

import com.ready.toeic.global.error.BaseException;
import com.ready.toeic.global.error.CommonErrorCode;
import com.ready.toeic.global.error.ErrorBody;
import com.ready.toeic.global.error.ErrorCode;
import java.util.List;

class AccountException extends BaseException {

    AccountException(ErrorCode errorCode) {
        super(errorCode);
    }

    private AccountException(List<ErrorBody.Field> fields) {
        super(CommonErrorCode.INVALID_INPUT, fields);
    }

    static AccountException invalid(List<ErrorBody.Field> fields) {
        return new AccountException(fields);
    }

    /** 로그인은 돼 있지만 그사이 탈퇴해 계정이 없음 */
    static AccountException gone() {
        return new AccountException(CommonErrorCode.UNAUTHENTICATED);
    }
}
