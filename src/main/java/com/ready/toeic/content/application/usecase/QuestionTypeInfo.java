package com.ready.toeic.content.application.usecase;

/** 유형 하나. @param group 묶음이 없으면 null */
public record QuestionTypeInfo(long typeId, int part, String name, int sortOrder, Group group) {

    public record Group(String code, String name, int sortOrder) {
    }
}
