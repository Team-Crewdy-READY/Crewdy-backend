package com.ready.toeic.learning.practice.domain.repository;

import com.ready.toeic.learning.practice.domain.PilotLearnerHistory;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/** 파일럿 지표를 계산할 기록을 읽는다. 이 계산에만 쓰고 API로 열지 않는다 (docs#187). */
public interface PilotHistoryRepository {

    /**
     * 그 주의 지표에 들 수 있는 학습자만 읽는다. 실제로 세는지는 {@code PilotMetricCalculator}가 정한다.
     *
     * @param weekStart 계산할 주의 월요일
     * @param excludedAccountIds 뺄 팀 계정
     */
    List<PilotLearnerHistory> findForWeek(LocalDate weekStart, Set<Long> excludedAccountIds);
}
