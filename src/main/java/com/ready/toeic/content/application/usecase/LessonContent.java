package com.ready.toeic.content.application.usecase;

/** @param body 글자로만 그린다. HTML로 해석하지 않는다 */
public record LessonContent(long lessonId, int part, long typeId, String title, String body) {
}
