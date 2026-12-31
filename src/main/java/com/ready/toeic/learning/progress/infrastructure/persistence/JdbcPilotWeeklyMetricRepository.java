package com.ready.toeic.learning.progress.infrastructure.persistence;

import com.ready.toeic.learning.progress.domain.PilotWeeklyMetric;
import com.ready.toeic.learning.progress.domain.repository.PilotWeeklyMetricRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class JdbcPilotWeeklyMetricRepository implements PilotWeeklyMetricRepository {

    private static final int METRICS = 4;   // D-051

    private final JdbcClient jdbc;

    JdbcPilotWeeklyMetricRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** 동시에 두 번 저장해도 서로 기다리다 멈추지 않게 늘 같은 순서로 넣는다. */
    @Override
    @Transactional
    public void saveIfAbsent(LocalDate weekStart, List<PilotWeeklyMetric> metrics, Instant calculatedAt) {
        for (PilotWeeklyMetric metric : metrics.stream().sorted(Comparator.comparing(PilotWeeklyMetric::metric)).toList()) {
            // INSERT IGNORE는 중복 말고 다른 오류도 숨겨서 쓰지 않는다
            jdbc.sql("""
                    INSERT INTO pilot_weekly_metric (week_start, metric, numerator, denominator, person_count, calculated_at)
                    VALUES (:weekStart, :metric, :numerator, :denominator, :personCount, :calculatedAt)
                    ON DUPLICATE KEY UPDATE id = id
                    """)
                    .param("weekStart", weekStart).param("metric", metric.metric())
                    .param("numerator", metric.numerator()).param("denominator", metric.denominator())
                    .param("personCount", metric.personCount())
                    .param("calculatedAt", LocalDateTime.ofInstant(calculatedAt, ZoneOffset.UTC))
                    .update();
        }
    }

    @Override
    public Set<LocalDate> findSavedWeeks(LocalDate from) {
        return jdbc.sql("SELECT week_start FROM pilot_weekly_metric WHERE week_start >= :from GROUP BY week_start HAVING COUNT(*) >= :metrics")
                .param("from", from).param("metrics", METRICS)
                .query(LocalDate.class).set();
    }
}
