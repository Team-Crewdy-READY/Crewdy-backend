package com.ready.toeic.learning.practice.application.usecase;

/**
 * 세트에 담을 문제 하나. 유형, 난이도, 개념은 <b>고른 때의</b> 값이고 나중에 문제를 고쳐도 바꾸지 않는다.
 * 모두 힌트가 되므로 제출 전 응답에 넣지 않는다 (개발규칙 1-1).
 *
 * @param conceptId 개념 목록이 정해지기 전에는 비어 있다
 */
public record QuestionPick(long questionId, long typeId, int difficulty, Long conceptId, Reason reason) {

    public enum Reason {
        /** 정답률이 낮은 유형 */
        LOW_ACCURACY,
        /** 적게 푼 유형 */
        LESS_SOLVED,
        /** 자유 학습에서 학습자가 직접 고름 */
        LEARNER_CHOICE
    }
}
