package com.ready.toeic.content.presentation.dto;

import com.ready.toeic.content.domain.ContentStatus;
import com.ready.toeic.content.domain.PermissionStatus;
import com.ready.toeic.content.domain.entity.LessonRepository;
import io.swagger.v3.oas.annotations.media.Schema;

public record LessonResponse(
        @Schema(example = "7") long lessonId,
        @Schema(example = "5") int part,
        @Schema(example = "전치사") String type,
        @Schema(example = "시간 전치사") String title,
        @Schema(example = "요일 앞에는 on을 쓴다.") String body,
        ContentStatus status,
        PermissionStatus permissionStatus) {

    public static LessonResponse of(LessonRepository.Row l) {
        return new LessonResponse(l.getId(), l.getPart(), l.getType(), l.getTitle(), l.getBody(), l.getStatus(), l.getPermissionStatus());
    }
}
