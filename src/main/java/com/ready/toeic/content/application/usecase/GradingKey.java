package com.ready.toeic.content.application.usecase;

import java.util.List;

/**
 * 채점용 값. 채점과 답을 저장한 뒤의 응답에만 쓰고 풀이 전 응답에 넣지 않는다 (개발규칙 1-1).
 *
 * @param translation 없으면 null
 * @param source PARTNER, AI
 * @param trapVersion 보기의 trap을 정한 목록의 버전
 */
public record GradingKey(long questionId, int part, long typeId, String answer, String explanation, String translation,
        String source, String trapVersion, List<Choice> choices) {

    /**
     * @param wrongReason 왜 답이 아닌지. 정답 보기는 null
     * @param trap 이 보기를 고르는 이유의 코드. 모르거나 정답 보기면 UNKNOWN
     * @param cause trap을 틀린 원인으로 바꾼 것
     */
    public record Choice(String label, String wrongReason, String trap, Cause cause) {
    }

    public enum Cause { TRAP, VOCA, GRAMMAR, UNKNOWN }
}
