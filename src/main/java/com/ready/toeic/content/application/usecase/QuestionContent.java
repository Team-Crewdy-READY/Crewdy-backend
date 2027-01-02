package com.ready.toeic.content.application.usecase;

import java.util.List;

/** 풀이용 값. 정답, 해설, 해석, 유형, 보기별 오답 이유의 칸을 두지 않는다 (개발규칙 1-1). */
public record QuestionContent(long questionId, int part, String sentence, List<Choice> choices) {

    /** @param label A~D */
    public record Choice(String label, String text) {
    }
}
