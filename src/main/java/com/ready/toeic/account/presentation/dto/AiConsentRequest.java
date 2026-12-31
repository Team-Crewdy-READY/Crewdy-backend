package com.ready.toeic.account.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record AiConsentRequest(
        @NotNull(message = "켤지 끌지 골라 주세요.") Boolean aiConsent,
        @Schema(description = "켤 때만 본다. GET /api/auth/consent의 version", example = "2026-12-v1") String consentVersion) {
}
