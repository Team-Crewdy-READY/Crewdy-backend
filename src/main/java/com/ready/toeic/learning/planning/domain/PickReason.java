package com.ready.toeic.learning.planning.domain;

/** 문제를 고른 이유. 세트에 함께 저장한다 (docs의 D03 「오늘 세트의 문제 고르기」) */
public enum PickReason {
    /** 정답률이 낮은 유형 */
    LOW_ACCURACY,
    /** 적게 푼 유형. 첫 세트, 짧은 진단, 유형을 고르지 않은 Part 5 자유 학습도 이것이다 */
    LESS_SOLVED,
    /** 자유 학습에서 유형이나 Part 6·7을 직접 고름. 자유 학습을 이을 때(docs#179) 쓰고 QuestionPicker는 내지 않는다 */
    LEARNER_CHOICE
}
