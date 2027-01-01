package com.ready.toeic.content.presentation.dto;

import com.ready.toeic.content.domain.ContentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/** 단어와 개념 자료에 함께 쓴다 */
public record StatusRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ContentStatus status,
        @Schema(description = "200자까지", example = "뜻이 틀림", requiredMode = Schema.RequiredMode.REQUIRED) String reason) {
}
