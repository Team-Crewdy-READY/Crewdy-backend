package com.ready.toeic.learning.planning.domain;

import java.util.List;

/**
 * 고른 결과. 유형, 난이도, 이유는 힌트가 되므로 제출 전 응답에 넣지 않는다 (개발규칙 1-1).
 *
 * @param picks 푸는 순서대로
 * @param allocations 한 문제라도 넣은 유형만, 유형 목록의 순서대로. count의 합은 picks의 수와 같다
 */
public record TodayPicks(List<Pick> picks, List<Allocation> allocations) {

    /** @param reason 그 문제가 속한 유형의 이유와 같다 */
    public record Pick(PickCandidate question, PickReason reason) {
    }

    public record Allocation(long typeId, int count, PickReason reason, int solved, int correct) {
    }
}
