package com.ready.toeic.account.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class PasswordHasherTest {

    final PasswordEncoder encoder = Mockito.spy(Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8());
    final PasswordHasher passwords = new PasswordHasher(encoder);

    @Test
    @DisplayName("[D01] 계정이나 비밀번호가 없어도 똑같이 한 번 계산하고 틀렸다고 한다")
    void 없는_계정도_계산한다() {
        assertThat(passwords.matches("made-up", null)).isFalse();
        Mockito.verify(encoder).matches(Mockito.eq("made-up"), Mockito.startsWith("$argon2id$"));
    }

    @Test
    @DisplayName("[D-097] Argon2로 저장하고, 72바이트가 넘는 한글 비밀번호도 끝까지 견준다")
    void 긴_한글도_견준다() {
        String hash = passwords.hash("가".repeat(64));
        assertThat(hash).startsWith("$argon2id$").doesNotContain("가");
        assertThat(passwords.matches("가".repeat(64), hash)).isTrue();
        assertThat(passwords.matches("가".repeat(63) + "나", hash)).isFalse();
    }
}
