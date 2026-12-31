package com.ready.toeic.learning.shared;

/** @param groupCode 유형 묶음의 코드 (D-058). 묶음이 없으면 null */
public record QuestionType(long typeId, int part, String groupCode) {
}
