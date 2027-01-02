package com.ready.toeic.account.application.service;

import com.ready.toeic.global.error.ErrorBody;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/** consent.json의 원본은 docs의 동의_문구다. 글자까지 같아야 하고, 글을 고치면 버전도 바꾼다 */
@Service
public class ConsentService {

    public static final String OUTDATED = "동의 내용이 바뀌었어요. 다시 확인해 주세요.";

    private final Consent current;

    ConsentService(JsonMapper json) throws IOException {
        try (InputStream file = new ClassPathResource("consent.json").getInputStream()) {
            current = json.readValue(file, Consent.class);
        }
    }

    public Consent current() {
        return current;
    }

    /** 읽은 글이 지금 글이 아니면 400 */
    void requireCurrent(String version) {
        List<ErrorBody.Field> wrong = problems(version);
        if (!wrong.isEmpty()) {
            throw AccountException.invalid(wrong);
        }
    }

    List<ErrorBody.Field> problems(String version) {
        return current.version().equals(version) ? List.of() : List.of(new ErrorBody.Field("consentVersion", OUTDATED));
    }
}
