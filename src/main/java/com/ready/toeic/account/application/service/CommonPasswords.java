package com.ready.toeic.account.application.service;

import com.ready.toeic.global.error.ErrorBody;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** 흔한 비밀번호는 거절한다 (D-097). 목록의 출처와 만든 방법은 common-passwords/README.md에 있다 */
@Component
class CommonPasswords {

    private final Set<String> common;

    CommonPasswords() throws IOException {
        common = new ClassPathResource("common-passwords/common-passwords.txt").getContentAsString(StandardCharsets.UTF_8)
                .lines().collect(Collectors.toUnmodifiableSet());
    }

    /** 대소문자만 바꾼 것도 흔한 것으로 본다 */
    List<ErrorBody.Field> problems(String field, String password) {
        return common.contains(password.toLowerCase(Locale.ROOT))
                ? List.of(new ErrorBody.Field(field, "너무 흔한 비밀번호예요. 다른 것으로 정해 주세요.")) : List.of();
    }
}
