package com.ready.toeic.content.presentation.dto;

import com.ready.toeic.content.domain.ContentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

public record WordStatusRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ContentStatus status,
        @Schema(description = "200자까지", example = "뜻이 틀림", requiredMode = Schema.RequiredMode.REQUIRED) String reason) {
}
