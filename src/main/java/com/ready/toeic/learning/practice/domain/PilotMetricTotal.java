package com.ready.toeic.learning.practice.domain;

/**
 * 한 주의 지표 하나. 계정을 알 수 있는 값을 담지 않는다.
 *
 * @param numerator 분자. 복습 이행률은 문제 수, 나머지는 사람 수
 * @param denominator 분모. 0이면 셀 것이 없던 주다 (D-092)
 * @param personCount 분모에 든 사람 수. 5명보다 적으면 보일 때 숨긴다 (D-051)
 */
public record PilotMetricTotal(PilotMetric metric, long numerator, long denominator, long personCount) {
}
