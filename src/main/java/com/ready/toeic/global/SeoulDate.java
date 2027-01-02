package com.ready.toeic.global;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** 하루의 기준은 Asia/Seoul 00:00이다 (개발규칙 1-5) */
public final class SeoulDate {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private SeoulDate() {
    }

    public static LocalDate today(Clock clock) {
        return clock.instant().atZone(SEOUL).toLocalDate();
    }

    public static Instant startOf(LocalDate day) {
        return day.atStartOfDay(SEOUL).toInstant();
    }
}
