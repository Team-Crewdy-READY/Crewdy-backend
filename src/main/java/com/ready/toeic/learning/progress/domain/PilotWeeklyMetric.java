package com.ready.toeic.learning.progress.domain;

/**
 * 저장할 지표 하나 (D-081). 계정을 알 수 있는 값을 담지 않는다.
 *
 * @param metric {@code pilot_weekly_metric}의 metric 값 (D-092)
 * @param denominator 0이면 셀 것이 없던 주다. 볼 때 미산정으로 한다 (D-092)
 * @param personCount 5명보다 적어도 저장하고 보일 때 숨긴다 (D-051)
 */
public record PilotWeeklyMetric(String metric, long numerator, long denominator, long personCount) {
}
