package com.ready.toeic.content.application.usecase;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** 다른 도메인이 개념 자료를 읽는 곳 (docs의 M1_도메인_내부_인터페이스 I02). 공개된 것만 준다 */
public interface LessonUseCase {

    /** 등록한 순서대로. 없으면 빈 목록 */
    List<LessonContent> findLessons(Collection<Long> typeIds);

    /** 없거나 숨겼으면 빈 값 */
    Optional<LessonContent> findLesson(long lessonId);
}
