package com.ready.toeic.learning.shared;

import java.util.List;
import java.util.Map;

/**
 * 한 학습자의 유형 통계. 현황, 추천, 계획, AI에 보내는 값이 모두 이것을 쓴다 (docs의 D03 「유형 통계」).
 *
 * @param types 받은 유형 목록과 같은 순서. 풀지 않은 유형도 있다
 * @param groups 유형 목록에 나온 순서. 언제 보일지는 부르는 쪽이 정한다 (D-103)
 * @param lowTypeIds 정답률이 낮은 유형. 낮은 것부터 2개까지
 * @param weakTypeIds 약한 유형. 낮은 것부터 2개까지. lowTypeIds와 다를 수 있다
 */
public record TypeStats(List<Type> types, List<Group> groups, List<Long> lowTypeIds, List<Long> weakTypeIds) {

    /**
     * totalSolved 말고는 모두 최근 20개까지로 센다.
     *
     * @param accuracy 반올림한 정수. 5개보다 적으면 null
     * @param change 지난주와의 차이(%p). 어느 한쪽의 정답률이 없으면 null
     * @param checkMore 더 확인해 볼 유형인지
     * @param totalSolved 20개로 자르지 않은 첫 풀이 수
     * @param averageElapsedMs 잰 시간이 없거나 Part 5가 아니면 null (D-103)
     */
    public record Type(long typeId, int part, int solved, int correct, Integer accuracy, Integer change, boolean checkMore,
                       int totalSolved, Long averageElapsedMs, Map<String, Integer> causeCounts) {
    }

    /** @param accuracy 반올림한 정수. 묶음의 합이 5개보다 적으면 null */
    public record Group(String groupCode, int solved, int correct, Integer accuracy) {
    }
}
