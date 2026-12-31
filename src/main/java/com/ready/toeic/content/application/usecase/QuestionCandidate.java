package com.ready.toeic.content.application.usecase;

/** 고를 수 있는 공개된 문제. @param conceptId 모르면 null */
public record QuestionCandidate(long questionId, long typeId, int difficulty, Long conceptId) {
}
