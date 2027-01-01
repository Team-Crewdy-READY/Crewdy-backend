package com.ready.toeic.account.presentation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @Schema(example = "learner@example.com")
        @NotBlank(message = "이메일을 넣어 주세요.") @Size(max = 254, message = "이메일이 너무 길어요.")
        @Pattern(regexp = READABLE, message = UNREADABLE) String email,
        @Schema(example = "made-up-password")
        @NotEmpty(message = "비밀번호를 넣어 주세요.") @Size(max = 128, message = "비밀번호가 너무 길어요.")
        @Pattern(regexp = READABLE, message = UNREADABLE) String password) {

    /** 짝이 없는 유니코드 반쪽은 저장하거나 계산할 수 없어 500이 난다 */
    private static final String READABLE = "\\P{Cs}*";
    private static final String UNREADABLE = "쓸 수 없는 글자가 있어요.";

    /** 기본 toString은 비밀번호를 그대로 적는다 */
    @Override
    public String toString() {
        return "LoginRequest";
    }
}
