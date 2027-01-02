package com.ready.toeic.account.presentation.dto;

import com.ready.toeic.account.application.service.ConsentService;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record EmailCodeRequest(
        @Schema(example = "learner@example.com")
        @NotBlank(message = AccountInput.EMAIL_MISSING) @Size(max = 254, message = AccountInput.EMAIL_LONG)
        @Pattern(regexp = AccountInput.EMAIL, message = AccountInput.EMAIL_WRONG) String email,
        @Schema(description = "GET /api/auth/consent의 version", example = "2026-12-v1")
        @NotNull(message = ConsentService.OUTDATED) String consentVersion) {

    public EmailCodeRequest {
        email = AccountInput.email(email);
    }

    @Override
    public String toString() {
        return "EmailCodeRequest";
    }
}
