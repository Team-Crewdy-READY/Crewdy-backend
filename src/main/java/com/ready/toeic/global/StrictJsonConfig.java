package com.ready.toeic.global;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.function.Function;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.deser.std.StdDeserializer;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.type.LogicalType;

/** 형식이 다른 값을 바꿔 읽지 않고 400으로 거절한다. application.yml의 spring.jackson으로 정할 수 없는 것만 둔다 */
@Configuration
class StrictJsonConfig {

    @Bean
    JsonMapperBuilderCustomizer strictJson() {
        return json -> json
                .withCoercionConfig(LogicalType.Textual, text -> text
                        .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
                .withCoercionConfig(LogicalType.OtherScalar, scalar -> scalar   // UUID
                        .setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail))
                .addModule(new SimpleModule("strict-time")
                        .addDeserializer(LocalDate.class, new TimeDeserializer<>(LocalDate.class, LocalDate::parse))
                        .addDeserializer(OffsetDateTime.class, new TimeDeserializer<>(OffsetDateTime.class, OffsetDateTime::parse))
                        .addDeserializer(Instant.class, new TimeDeserializer<>(Instant.class, Instant::parse)));
    }

    /** 기본은 빈 배열과 빈 글자를 null로, [2099,1,13]을 날짜로, 1을 1970년으로 읽는다 */
    private static class TimeDeserializer<T> extends StdDeserializer<T> {

        private final Class<T> type;
        private final Function<String, T> parse;

        TimeDeserializer(Class<T> type, Function<String, T> parse) {
            super(type);
            this.type = type;
            this.parse = parse;
        }

        @Override
        public T deserialize(JsonParser json, DeserializationContext context) {
            if (!json.hasToken(JsonToken.VALUE_STRING)) {
                return type.cast(context.handleUnexpectedToken(type, json));
            }
            try {
                return parse.apply(json.getString());
            } catch (DateTimeException e) {
                return type.cast(context.handleWeirdStringValue(type, json.getString(), "ISO 8601 형식이 아님"));
            }
        }
    }
}
