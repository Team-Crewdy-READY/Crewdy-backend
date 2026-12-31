package com.ready.toeic.global.error;

import org.springframework.http.HttpStatus;

/** 오류 코드. 이름과 상태는 docs의 API명세서 1-6 표와 같다. 기능의 코드는 그 기능의 폴더에서 enum으로 구현한다. */
public interface ErrorCode {

    /** 응답의 code. enum의 이름을 그대로 쓴다 */
    String name();

    HttpStatus status();

    /** 화면에 보일 글. 정답, 이메일, SQL, 예외 이름을 넣지 않는다 */
    String message();
}
