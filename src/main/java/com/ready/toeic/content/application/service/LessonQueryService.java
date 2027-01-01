package com.ready.toeic.content.application.service;

import com.ready.toeic.content.application.usecase.LessonContent;
import com.ready.toeic.content.application.usecase.LessonUseCase;
import com.ready.toeic.content.domain.ContentStatus;
import com.ready.toeic.content.domain.entity.Lesson;
import com.ready.toeic.content.domain.entity.LessonRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class LessonQueryService implements LessonUseCase {

    private final LessonRepository lessons;

    LessonQueryService(LessonRepository lessons) {
        this.lessons = lessons;
    }

    @Override
    public List<LessonContent> findLessons(Collection<Long> typeIds) {
        return lessons.findByTypeIdInAndStatusOrderById(typeIds, ContentStatus.PUBLISHED).stream().map(LessonQueryService::toContent).toList();
    }

    @Override
    public Optional<LessonContent> findLesson(long lessonId) {
        return lessons.findByIdAndStatus(lessonId, ContentStatus.PUBLISHED).map(LessonQueryService::toContent);
    }

    private static LessonContent toContent(Lesson lesson) {
        return new LessonContent(lesson.getId(), lesson.getPart(), lesson.getTypeId(), lesson.getTitle(), lesson.getBody());
    }
}
