package com.ready.toeic.account.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import com.ready.toeic.account.application.port.AccountMailPort;
import com.ready.toeic.account.domain.CodePurpose;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class MailAdapterTest {

    static final String EMAIL = "learner@example.com";

    @Test
    @DisplayName("[docs#171] 개발 PC에서만 콘솔에 번호를 보인다")
    void 개발_PC에서는_보인다(CapturedOutput output) {
        send("local");
        assertThat(output.getOut()).contains(EMAIL + " 인증번호 012345", EMAIL + " 이미 가입했어요");
    }

    @Test
    @DisplayName("[docs#171] 서버와 프로필이 없는 곳에서는 경고만 남기고 이메일과 번호를 적지 않는다")
    void 서버에서는_경고만_남긴다(CapturedOutput output) {
        for (String profile : new String[] {"demo", "prod", ""}) {
            send(profile);
        }
        assertThat(output.toString().split("메일 발송이 아직 없어 보내지 않음", -1)).hasSize(7);
        assertThat(output).contains("WARN").doesNotContain(EMAIL, "012345");
    }

    private static void send(String profile) {
        new ApplicationContextRunner().withPropertyValues("spring.profiles.active=" + profile)
                .withUserConfiguration(ConsoleMailAdapter.class, UnsentMailAdapter.class).run(context -> {
                    AccountMailPort mail = context.getBean(AccountMailPort.class);
                    mail.sendCode(EMAIL, CodePurpose.SIGNUP, "012345");
                    mail.sendAlreadySignedUp(EMAIL);
                });
    }
}
