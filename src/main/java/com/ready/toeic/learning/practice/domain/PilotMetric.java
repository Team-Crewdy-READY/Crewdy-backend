package com.ready.toeic.learning.practice.domain;

/** 파일럿 지표 네 개 (D-051). 이름은 pilot_weekly_metric의 metric 값과 같다 (D-092) */
public enum PilotMetric {
    /** 3주차 학습 비율 */
    WEEK3_LEARNING,
    /** 첫 진단 완료율 */
    INITIAL_DIAGNOSIS_COMPLETION,
    /** 다음 날 재방문율 */
    NEXT_DAY_RETURN,
    /** 복습 이행률 */
    REVIEW_ADHERENCE
}
