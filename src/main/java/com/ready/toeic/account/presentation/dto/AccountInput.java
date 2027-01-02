package com.ready.toeic.account.presentation.dto;

import com.ready.toeic.account.domain.EmailAddress;

/** 가입과 재설정이 함께 쓰는 입력 기준 (D-097) */
final class AccountInput {

    static final String EMAIL_MISSING = "이메일을 넣어 주세요.";
    /** 빈 글자는 @NotBlank가 알린다. 공백, 줄바꿈, 보이지 않는 글자와 두 번째 @를 막아 다른 사람에게 메일을 보낼 수 없다 */
    static final String EMAIL = "|[^\\p{Z}\\p{C}@]+@[^\\p{Z}\\p{C}@]+";
    static final String EMAIL_WRONG = "이메일 형식이 아니에요.";
    static final String EMAIL_LONG = "이메일이 너무 길어요.";

    static final String CODE_MISSING = "인증번호를 넣어 주세요.";
    static final String CODE = "|[0-9]{6}";
    static final String CODE_WRONG = "숫자 6자리를 넣어 주세요.";

    static final String PASSWORD_MISSING = "비밀번호를 넣어 주세요.";
    /** 정규식은 이모지도 한 글자로 센다. 짝이 없는 유니코드 반쪽(Cs)은 계산할 수 없어 막는다 */
    static final String PASSWORD = "\\P{Cs}{10,64}";
    static final String PASSWORD_WRONG = "10자부터 64자까지 넣어 주세요.";

    private AccountInput() {
    }

    /** 소문자로 바꾸면 길어지는 글자가 있어 길이를 재기 전에 바꾼다 */
    static String email(String email) {
        return email == null ? null : EmailAddress.normalize(email);
    }
}
