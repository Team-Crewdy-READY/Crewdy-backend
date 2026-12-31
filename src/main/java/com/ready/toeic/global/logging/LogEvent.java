package com.ready.toeic.global.logging;

/**
 * 세어서 데이터로 쓰는 로그의 이름. 함께 남길 값은 docs의 아키텍처 5장 표에 있다.
 * {@code log.atInfo().addKeyValue("event", LogEvent.STUDY_STARTED).addKeyValue("count", 20).log("학습을 시작함")}
 */
public enum LogEvent {
    STUDY_STARTED,
    ANSWER_SUBMITTED,
    STUDY_COMPLETED,
    REVIEW_SUBMITTED,
    WORD_SUBMITTED,
    AI_COMPLETED,
    AI_FELL_BACK,
    IMPORT_COMPLETED,
    IMPORT_REJECTED
}
