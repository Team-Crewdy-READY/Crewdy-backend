package com.ready.toeic.global.error;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.stream.Collectors;
import org.apache.catalina.connector.ClientAbortException;
import org.apache.coyote.BadRequestException;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.apache.tomcat.util.http.fileupload.FileUploadException;
import org.apache.tomcat.util.http.fileupload.MultipartStream.IllegalBoundaryException;
import org.apache.tomcat.util.http.fileupload.MultipartStream.MalformedStreamException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import tools.jackson.core.JacksonException;

/** 모든 오류를 여기서 응답한다. 보안 필터의 401과 403도 이리로 보낸다 (SecurityConfig). */
@RestControllerAdvice
class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String UNREADABLE = "값의 형식이 맞지 않아요.";

    @ExceptionHandler
    ResponseEntity<ErrorBody> handle(BaseException e) {
        return respond(e.errorCode(), e.errorCode().status(), HttpHeaders.EMPTY, e.fields());
    }

    @ExceptionHandler
    ResponseEntity<ErrorBody> handle(TooManyAttemptsException e) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(e.retryAfterSeconds()));
        return respond(e.errorCode(), e.errorCode().status(), headers, e.fields());
    }

    @ExceptionHandler
    ResponseEntity<ErrorBody> handle(BindException e) {
        return invalid(e.getFieldErrors().stream()
                .map(f -> new ErrorBody.Field(f.getField(), f.isBindingFailure() ? UNREADABLE : f.getDefaultMessage())).toList());
    }

    @ExceptionHandler
    ResponseEntity<ErrorBody> handle(HandlerMethodValidationException e) {
        return invalid(e.getParameterValidationResults().stream()
                .flatMap(r -> r.getResolvableErrors().stream()
                        .map(m -> new ErrorBody.Field(m instanceof FieldError f ? f.getField() : r.getMethodParameter().getParameterName(), m.getDefaultMessage()))).toList());
    }

    @ExceptionHandler
    ResponseEntity<ErrorBody> handle(MethodArgumentTypeMismatchException e) {
        return invalid(List.of(new ErrorBody.Field(e.getName(), UNREADABLE)));
    }

    @ExceptionHandler
    ResponseEntity<ErrorBody> handle(MissingServletRequestParameterException e) {
        return invalid(List.of(new ErrorBody.Field(e.getParameterName(), "꼭 필요한 값이에요.")));
    }

    @ExceptionHandler
    ResponseEntity<ErrorBody> handle(MissingServletRequestPartException e) {
        return invalid(List.of(new ErrorBody.Field(e.getRequestPartName(), "꼭 필요한 값이에요.")));
    }

    /** 올리다가 끊겼거나 형식이 깨진 파일은 400, 너무 큰 파일은 Spring이 정한 413, 디스크가 차서 저장하지 못한 것은 우리 오류다 */
    @ExceptionHandler
    ResponseEntity<ErrorBody> handle(MultipartException e) {
        if (e instanceof ErrorResponse spring) {
            return respond(spring.getStatusCode().value(), spring.getHeaders());
        }
        return isServerFault(e) ? handle((Exception) e) : invalid(List.of());
    }

    @ExceptionHandler
    ResponseEntity<ErrorBody> handle(HttpMessageNotReadableException e) {
        if (e.getCause() instanceof JacksonException json && !json.getPath().isEmpty()) {
            String name = json.getPath().stream()
                    .map(r -> r.getPropertyName() == null ? "[" + r.getIndex() + "]" : r.getPropertyName())
                    .collect(Collectors.joining(".")).replace(".[", "[");
            return invalid(List.of(new ErrorBody.Field(name, UNREADABLE)));
        }
        return invalid(List.of());
    }

    /** Tomcat이 주소나 폼을 읽지 못했다. 깨졌으면 400, 너무 크면 413이다 */
    @ExceptionHandler
    ResponseEntity<ErrorBody> handle(InvalidParameterException e) {
        return respond(e.getErrorCode(), HttpHeaders.EMPTY);
    }

    @ExceptionHandler
    ResponseEntity<ErrorBody> handle(AuthenticationException e) {
        return respond(CommonErrorCode.UNAUTHENTICATED);
    }

    @ExceptionHandler
    ResponseEntity<ErrorBody> handle(AccessDeniedException e) {
        return respond(e instanceof CsrfException ? CommonErrorCode.CSRF_INVALID : CommonErrorCode.FORBIDDEN);
    }

    /** 나머지. Spring이 4xx로 정한 것은 그 상태를 쓰고, 아니면 우리 오류다 */
    @ExceptionHandler
    ResponseEntity<ErrorBody> handle(Exception e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {   // JSON을 쓰던 중이면 여러 겹에 싸여 온다
            if (cause instanceof ClientAbortException) {
                return null;   // 상대가 끊어 답할 곳도 고칠 사람도 없다 (아키텍처 5장). 느려서 읽다 만 것은 Tomcat이 /error로 보내 400이 나간다
            }
        }
        if (e instanceof ErrorResponse spring && spring.getStatusCode().is4xxClientError()) {
            return respond(spring.getStatusCode().value(), spring.getHeaders());
        }
        Throwable safe = withoutSqlMessage(e);
        // 서버의 로그에는 예외의 글이 남지 않아 종류를 따로 적는다 (SafeStackTraceConverter)
        log.error("처리하지 못한 오류: {}", safe == e ? e.getClass().getName() : safe.getMessage(), safe);
        return respond(CommonErrorCode.INTERNAL_ERROR);
    }

    private static ResponseEntity<ErrorBody> invalid(List<ErrorBody.Field> fields) {
        return respond(CommonErrorCode.INVALID_INPUT, CommonErrorCode.INVALID_INPUT.status(), HttpHeaders.EMPTY, fields);
    }

    /** 끊긴 연결은 맨 끝 원인이 그냥 IOException이라, 그것을 감싼 BadRequestException(ClientAbortException의 부모)을 찾는다 */
    private static boolean isServerFault(MultipartException e) {
        Throwable root = e;
        while (root.getCause() != null) {
            root = root.getCause();
            if (root instanceof BadRequestException) {
                return false;
            }
        }
        return root instanceof IOException && !(root instanceof FileUploadException || root instanceof MalformedStreamException
                || root instanceof IllegalBoundaryException);
    }

    /** DB 오류의 글에는 저장하려던 이메일 같은 값이 들어 있다 (예: Duplicate entry). 종류와 위치만 남긴다 */
    private static Throwable withoutSqlMessage(Exception e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql) {
                Exception safe = new Exception("%s (SQLState %s, 오류 번호 %d)".formatted(e.getClass().getName(), sql.getSQLState(), sql.getErrorCode()));
                safe.setStackTrace(e.getStackTrace());
                return safe;
            }
        }
        return e;
    }

    /** Spring이나 Tomcat이 정한 상태로 응답한다 */
    static ResponseEntity<ErrorBody> respond(int status, HttpHeaders headers) {
        CommonErrorCode code = CommonErrorCode.of(status);
        // 이 코드만 상태가 여럿이다 (405, 406, 415)
        return respond(code, code == CommonErrorCode.UNSUPPORTED_REQUEST ? HttpStatusCode.valueOf(status) : code.status(), headers, List.of());
    }

    private static ResponseEntity<ErrorBody> respond(CommonErrorCode code) {
        return respond(code, code.status(), HttpHeaders.EMPTY, List.of());
    }

    /** 형식을 정해 둔다. 정하지 않으면 Accept가 JSON이 아닐 때 본문이 비어 나간다 */
    private static ResponseEntity<ErrorBody> respond(ErrorCode code, HttpStatusCode status, HttpHeaders headers, List<ErrorBody.Field> fields) {
        return ResponseEntity.status(status).headers(headers).contentType(MediaType.APPLICATION_JSON).body(ErrorBody.of(code, fields));
    }
}
