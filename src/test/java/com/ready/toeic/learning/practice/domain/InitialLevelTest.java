package com.ready.toeic.learning.practice.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class InitialLevelTest {

    @ParameterizedTest(name = "목표 {0} → 수준 {1}")
    @CsvSource({"10, 2", "695, 2", "700, 3", "795, 3", "800, 4", "990, 4", ", 3"})
    @DisplayName("[5-9] 처음 수준은 600점대 이하 2, 700점대 3, 800점 이상 4, 목표가 없으면 3이다")
    void 처음_수준(Integer targetScore, int expected) {
        assertThat(InitialLevel.of(targetScore)).isEqualTo(expected);
    }
}
