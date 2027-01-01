package com.ready.toeic.content.domain;

/** 문제를 숨기는 이유의 종류 (API명세서 8-1). 단어와 개념 자료에는 받지 않는다 */
public enum HideReason {
    /** 정답 오류 */
    WRONG_ANSWER,
    /** 그 밖의 내용 오류 */
    WRONG_CONTENT,
    /** 권리 확인 */
    RIGHTS,
    OTHER
}
