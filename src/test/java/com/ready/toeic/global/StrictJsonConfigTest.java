package com.ready.toeic.global;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;

/** 아직 요청에 없는 형식도 여기서 본다. 답을 내는 API가 생기면 {"choice":1}이 B로 채점된다 */
@JsonTest
@Import(StrictJsonConfig.class)
class StrictJsonConfigTest {

    @Autowired
    JsonMapper json;

    enum Choice { A, B }

    record Body(Choice choice, UUID id, OffsetDateTime at, Instant instant, LocalDate day, Integer count, String text, Boolean done) {
    }

    @ParameterizedTest
    @DisplayName("[API 1-4] 형식이 다른 값은 바꿔 읽지 않는다")
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            choice  | 1
            choice  | "1"
            choice  | ""
            choice  | " "
            choice  | "a"
            choice  | []
            id      | ""
            id      | " "
            id      | 1
            id      | []
            at      | 1
            at      | 1.5
            at      | ""
            at      | "1"
            at      | []
            instant | 1
            instant | ""
            day     | 1
            day     | ""
            count   | "12"
            count   | 1.5
            count   | ""
            text    | 1
            text    | true
            done    | 1
            done    | "true"
            """)
    void 바꿔_읽지_않는다(String field, String value) {
        assertThatThrownBy(() -> json.readValue("{\"" + field + "\":" + value + "}", Body.class)).isInstanceOf(MismatchedInputException.class);
    }

    @Test
    @DisplayName("[API 1-2, 1-4] 맞는 형식은 그대로 읽고, 없는 칸과 null은 null이다")
    void 맞는_형식은_읽는다() {
        Body body = json.readValue("""
                {"choice":"B","id":"0b0e7c52-7a53-4c39-9f0a-5d8a1f3a2c11","at":"2027-01-13T09:00:00+09:00","instant":"2027-01-13T00:00:00Z",
                 "day":"2027-01-13","count":1,"text":"1","done":true}""", Body.class);
        assertThat(body).isEqualTo(new Body(Choice.B, UUID.fromString("0b0e7c52-7a53-4c39-9f0a-5d8a1f3a2c11"), OffsetDateTime.parse("2027-01-13T09:00:00+09:00"),
                Instant.parse("2027-01-13T00:00:00Z"), LocalDate.of(2027, 1, 13), 1, "1", true));
        assertThat(json.readValue("{\"choice\":null,\"id\":null,\"at\":null,\"day\":null}", Body.class)).isEqualTo(new Body(null, null, null, null, null, null, null, null));
    }
}
