package com.ready.toeic.account.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @Schema(example = "learner@example.com")
        @NotBlank(message = "이메일을 넣어 주세요.") @Size(max = 254, message = "이메일이 너무 길어요.") String email,
        @Schema(example = "made-up-password")
        @NotEmpty(message = "비밀번호를 넣어 주세요.") String password) {

    /** 기본 toString은 비밀번호를 그대로 적는다 */
    @Override
    public String toString() {
        return "LoginRequest";
    }
}
