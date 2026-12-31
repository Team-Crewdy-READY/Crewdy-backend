package com.ready.toeic.content.application.usecase;

/** 문제의 지금 상태와 지금 유형. @param replacedById 고친 새 문제. 없으면 null (D-067) */
public record QuestionStatus(long questionId, boolean published, int part, long typeId, Long replacedById) {
}
