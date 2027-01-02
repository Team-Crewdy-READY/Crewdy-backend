package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;

import com.ready.toeic.learning.progress.domain.PilotWeeklyMetric;
import com.ready.toeic.learning.progress.domain.repository.PilotWeeklyMetricRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class PilotWeeklyMetricDbTest {

    static final LocalDate MONDAY = LocalDate.of(2027, 2, 1);
    static final Instant AT = Instant.parse("2027-02-07T19:00:00Z");
    static final List<String> NAMES = List.of("WEEK3_LEARNING", "INITIAL_DIAGNOSIS_COMPLETION", "NEXT_DAY_RETURN", "REVIEW_ADHERENCE");

    @Autowired
    PilotWeeklyMetricRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void clear() {
        jdbc.update("DELETE FROM pilot_weekly_metric");
    }

    @Test
    @DisplayName("[NFR-OPS-002] 같은 주를 두 번 저장해도 네 줄이고 처음 값과 시각이 그대로다")
    void 처음_값을_지킨다() {
        repository.saveIfAbsent(MONDAY, metrics(1), AT);
        repository.saveIfAbsent(MONDAY, metrics(2), AT.plusSeconds(60));

        assertThat(numerators()).containsExactly(1, 1, 1, 1);
        assertThat(jdbc.queryForList("SELECT DISTINCT DATE_FORMAT(calculated_at, '%Y-%m-%d %T') FROM pilot_weekly_metric", String.class))
                .containsExactly("2027-02-07 19:00:00");
    }

    @Test
    @DisplayName("[D-081] 분자, 분모, 사람 수를 제자리에 저장하고, 다시 저장해도 셋 다 처음 값이다")
    void 세_숫자를_저장한다() {
        repository.saveIfAbsent(MONDAY, List.of(new PilotWeeklyMetric("REVIEW_ADHERENCE", 3, 7, 5)), AT);
        repository.saveIfAbsent(MONDAY, List.of(new PilotWeeklyMetric("REVIEW_ADHERENCE", 4, 8, 6)), AT);
        assertThat(jdbc.queryForMap("SELECT metric, numerator, denominator, person_count FROM pilot_weekly_metric WHERE week_start = ?", MONDAY))
                .containsExactlyInAnyOrderEntriesOf(Map.of("metric", "REVIEW_ADHERENCE", "numerator", 3, "denominator", 7, "person_count", 5));
    }

    @Test
    @DisplayName("[docs#187] 동시에 저장해도 네 줄이고 한쪽의 값만 남는다")
    void 동시에_저장한다() throws Exception {
        for (int i = 0; i < 10; i++) {
            clear();
            CyclicBarrier start = new CyclicBarrier(2);
            try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
                List<Callable<Void>> both = Stream.of(1, 2).<Callable<Void>>map(value -> () -> {
                    start.await(10, TimeUnit.SECONDS);
                    // 넣는 순서가 달라도 서로 막지 않는다
                    repository.saveIfAbsent(MONDAY, value == 1 ? metrics(1) : metrics(2).reversed(), AT);
                    return null;
                }).toList();
                for (Future<Void> done : pool.invokeAll(both)) {
                    done.get();
                }
            }
            assertThat(numerators()).hasSize(4);
            assertThat(numerators().stream().distinct()).hasSize(1);
        }
    }

    @Test
    @DisplayName("[docs#187] 일부만 저장된 주는 끝난 것으로 보지 않고, 다시 저장하면 빠진 지표만 채운다")
    void 빠진_지표만_채운다() {
        repository.saveIfAbsent(MONDAY, metrics(1).subList(0, 3), AT);
        assertThat(repository.findSavedWeeks(MONDAY)).isEmpty();

        repository.saveIfAbsent(MONDAY, metrics(2), AT);
        assertThat(numerators()).containsExactlyInAnyOrder(1, 1, 1, 2);
        assertThat(repository.findSavedWeeks(MONDAY)).containsExactly(MONDAY);
        assertThat(repository.findSavedWeeks(MONDAY.plusDays(1))).isEmpty();
    }

    private List<Integer> numerators() {
        return jdbc.queryForList("SELECT numerator FROM pilot_weekly_metric WHERE week_start = ?", Integer.class, MONDAY);
    }

    private static List<PilotWeeklyMetric> metrics(long value) {
        return NAMES.stream().map(name -> new PilotWeeklyMetric(name, value, 10, 10)).toList();
    }
}
