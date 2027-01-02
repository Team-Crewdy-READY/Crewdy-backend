package com.ready.toeic.account.domain;

import java.util.Locale;

/** 이메일은 앞뒤 공백을 빼고 대소문자를 구분하지 않는다. 저장, 조회, 횟수에 모두 이것을 쓴다 (D-097) */
public final class EmailAddress {

    private EmailAddress() {
    }

    public static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
