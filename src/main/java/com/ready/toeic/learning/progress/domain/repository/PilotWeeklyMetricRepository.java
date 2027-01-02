package com.ready.toeic.learning.progress.domain.repository;

import com.ready.toeic.learning.progress.domain.PilotWeeklyMetric;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

public interface PilotWeeklyMetricRepository {

    /** 그 주의 지표를 한 번에 저장한다. 이미 있는 (주, 지표)는 처음 값을 그대로 둔다 (D-087). */
    void saveIfAbsent(LocalDate weekStart, List<PilotWeeklyMetric> metrics, Instant calculatedAt);

    /** 네 지표가 모두 있는 주의 월요일 */
    Set<LocalDate> findSavedWeeks(LocalDate from);
}
