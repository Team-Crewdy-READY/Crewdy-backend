package com.ready.toeic.account.presentation.dto;

import com.ready.toeic.account.application.service.ConsentService;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 역할은 받지 않는다. 보내도 학습자로 가입된다 (D-025) */
public record SignupRequest(
        @Schema(example = "김토익")
        @NotNull(message = NAME_MISSING)
        @Pattern(regexp = VISIBLE, message = NAME_MISSING)
        @Pattern(regexp = "\\P{Cs}{0,30}", message = "30자까지 넣어 주세요.") String name,
        @Schema(example = "learner@example.com")
        @NotBlank(message = AccountInput.EMAIL_MISSING) @Size(max = 254, message = AccountInput.EMAIL_LONG)
        @Pattern(regexp = AccountInput.EMAIL, message = AccountInput.EMAIL_WRONG) String email,
        @Schema(example = "made-up-password")
        @NotNull(message = AccountInput.PASSWORD_MISSING)
        @Pattern(regexp = AccountInput.PASSWORD, message = AccountInput.PASSWORD_WRONG) String password,
        @Schema(example = "012345")
        @NotBlank(message = AccountInput.CODE_MISSING)
        @Pattern(regexp = AccountInput.CODE, message = AccountInput.CODE_WRONG) String emailCode,
        @Schema(description = "GET /api/auth/consent의 version", example = "2026-12-v1")
        @NotNull(message = ConsentService.OUTDATED) String consentVersion,
        @NotNull(message = "AI 분석에 동의할지 골라 주세요.") Boolean aiConsent) {

    private static final String NAME_MISSING = "이름을 넣어 주세요.";
    /** 보이는 글자가 하나는 있어야 한다. 뒤의 것은 이름으로는 글자지만 보이지 않는 것들이다 (한글 채움 문자 등). 화면의 기준과 같다 */
    private static final String VISIBLE = "(?s).*[^\\p{C}\\p{Z}\\u034F\\u115F\\u1160\\u17B4\\u17B5\\u180B-\\u180F\\u3164\\uFE00-\\uFE0F\\uFFA0\\x{E0100}-\\x{E01EF}].*";

    public SignupRequest {
        name = name == null ? null : name.strip();
        email = AccountInput.email(email);
    }

    @Override
    public String toString() {
        return "SignupRequest";
    }
}
