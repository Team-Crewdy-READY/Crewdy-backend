package com.ready.toeic.account.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PasswordResetRequest(
        @Schema(example = "learner@example.com")
        @NotBlank(message = AccountInput.EMAIL_MISSING) @Size(max = 254, message = AccountInput.EMAIL_LONG)
        @Pattern(regexp = AccountInput.EMAIL, message = AccountInput.EMAIL_WRONG) String email,
        @Schema(example = "012345")
        @NotBlank(message = AccountInput.CODE_MISSING)
        @Pattern(regexp = AccountInput.CODE, message = AccountInput.CODE_WRONG) String emailCode,
        @Schema(example = "made-up-password")
        @NotNull(message = AccountInput.PASSWORD_MISSING)
        @Pattern(regexp = AccountInput.PASSWORD, message = AccountInput.PASSWORD_WRONG) String newPassword) {

    public PasswordResetRequest {
        email = AccountInput.email(email);
    }

    @Override
    public String toString() {
        return "PasswordResetRequest";
    }
}
