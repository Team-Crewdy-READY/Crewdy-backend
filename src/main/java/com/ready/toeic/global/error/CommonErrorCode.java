package com.ready.toeic.global.error;

import org.springframework.http.HttpStatus;

/** 여러 기능이 함께 쓰는 오류 코드 */
public enum CommonErrorCode implements ErrorCode {

    INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력한 내용을 확인해 주세요."),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "다시 로그인해 주세요."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "볼 수 없는 화면이에요."),
    CSRF_INVALID(HttpStatus.FORBIDDEN, "요청을 확인하지 못했어요. 다시 시도해 주세요."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "찾을 수 없어요."),
    UNSUPPORTED_REQUEST(HttpStatus.METHOD_NOT_ALLOWED, "처리할 수 없는 요청이에요."),
    FILE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "파일이 너무 커요."),
    TOO_MANY_ATTEMPTS(HttpStatus.TOO_MANY_REQUESTS, "잠시 뒤에 다시 시도해 주세요."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "잠시 뒤 다시 시도해 주세요.");

    private final HttpStatus status;
    private final String message;

    CommonErrorCode(HttpStatus status, String message) {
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

    /** Spring이나 Tomcat이 정한 상태를 우리 코드로 바꾼다 */
    static CommonErrorCode of(int status) {
        return switch (status) {
            case 401 -> UNAUTHENTICATED;
            case 403 -> FORBIDDEN;
            case 404 -> NOT_FOUND;
            case 405, 406, 415 -> UNSUPPORTED_REQUEST;
            case 413 -> FILE_TOO_LARGE;
            case 429 -> TOO_MANY_ATTEMPTS;
            default -> status >= 400 && status < 500 ? INVALID_INPUT : INTERNAL_ERROR;
        };
    }
}
