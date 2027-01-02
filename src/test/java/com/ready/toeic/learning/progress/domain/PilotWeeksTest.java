package com.ready.toeic.learning.progress.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 2027-02-01은 월요일이다. */
class PilotWeeksTest {

    static final LocalDate MONDAY = LocalDate.of(2027, 2, 1);

    @ParameterizedTest(name = "{0}에 보는 마지막 주는 {1}")
    @CsvSource({"2027-01-31, 2027-01-18", "2027-02-01, 2027-01-25", "2027-02-07, 2027-01-25", "2027-02-08, 2027-02-01"})
    @DisplayName("[D-087] 끝난 주만 본다. 일요일까지는 그 주를 보지 않고 월요일부터 본다")
    void 끝난_주만_본다(LocalDate today, LocalDate lastWeek) {
        assertThat(PilotWeeks.missing(today, Set.of())).hasSize(4).last().isEqualTo(lastWeek);
    }

    @Test
    @DisplayName("[docs#187] 서버가 꺼져 저장하지 못한 주만 오래된 것부터 준다")
    void 빠진_주만_준다() {
        assertThat(PilotWeeks.missing(MONDAY.plusDays(1), Set.of(MONDAY.minusWeeks(4), MONDAY.minusWeeks(2))))
                .containsExactly(MONDAY.minusWeeks(3), MONDAY.minusWeeks(1));
    }

    @Test
    @DisplayName("[docs#187] 모두 저장했으면 매일 돌아도 할 일이 없다")
    void 다_저장했으면_비어_있다() {
        LocalDate oldest = PilotWeeks.oldest(MONDAY);
        assertThat(oldest).isEqualTo(MONDAY.minusWeeks(4));
        assertThat(PilotWeeks.missing(MONDAY, Set.of(oldest, oldest.plusWeeks(1), oldest.plusWeeks(2), oldest.plusWeeks(3)))).isEmpty();
    }
}
