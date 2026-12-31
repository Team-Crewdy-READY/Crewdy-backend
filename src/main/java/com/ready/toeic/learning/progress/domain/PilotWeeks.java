package com.ready.toeic.learning.progress.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

/** 파일럿 지표를 계산할 주를 정한다. 서버가 꺼져 있던 주는 다음 날 채운다 (PM, 2026-12-31, docs#187). */
public final class PilotWeeks {

    private static final int LOOK_BACK_WEEKS = 4;

    private PilotWeeks() {
    }

    /**
     * @param today 한국 날짜
     * @param savedWeeks 네 지표가 모두 저장된 주의 월요일
     * @return 끝난 최근 4주 가운데 아직 저장하지 않은 주의 월요일. 오래된 것부터다
     */
    public static List<LocalDate> missing(LocalDate today, Set<LocalDate> savedWeeks) {
        LocalDate oldest = oldest(today);
        return IntStream.range(0, LOOK_BACK_WEEKS).mapToObj(oldest::plusWeeks).filter(week -> !savedWeeks.contains(week)).toList();
    }

    /** 다시 볼 가장 오래된 주의 월요일 */
    public static LocalDate oldest(LocalDate today) {
        return today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(LOOK_BACK_WEEKS);
    }
}
