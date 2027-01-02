package com.ready.toeic;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 기본 계정을 만들지 않는다. 켜 두면 임시 비밀번호가 로그에 찍힌다. */
@EnableScheduling
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class ToeicApplication {

    public static void main(String[] args) {
        SpringApplication.run(ToeicApplication.class, args);
    }
}
