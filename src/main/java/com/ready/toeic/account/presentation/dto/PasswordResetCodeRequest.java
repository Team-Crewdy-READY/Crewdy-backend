package com.ready.toeic.account.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PasswordResetCodeRequest(
        @Schema(example = "learner@example.com")
        @NotBlank(message = AccountInput.EMAIL_MISSING) @Size(max = 254, message = AccountInput.EMAIL_LONG)
        @Pattern(regexp = AccountInput.EMAIL, message = AccountInput.EMAIL_WRONG) String email) {

    public PasswordResetCodeRequest {
        email = AccountInput.email(email);
    }

    @Override
    public String toString() {
        return "PasswordResetCodeRequest";
    }
}
