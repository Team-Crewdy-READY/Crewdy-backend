package com.ready.toeic.content.presentation.dto;

import com.ready.toeic.content.domain.ContentStatus;
import com.ready.toeic.content.domain.HideReason;
import io.swagger.v3.oas.annotations.media.Schema;

public record QuestionStatusRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ContentStatus status,
        @Schema(description = "숨길 때만 꼭 넣는다", nullable = true) HideReason reasonCode,
        @Schema(description = "200자까지", example = "보기 두 개가 정답이 됨", requiredMode = Schema.RequiredMode.REQUIRED) String reason) {
}
