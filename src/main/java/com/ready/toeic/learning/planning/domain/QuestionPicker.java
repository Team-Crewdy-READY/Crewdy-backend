package com.ready.toeic.learning.planning.domain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/** 오늘 세트의 문제를 고른다 (docs의 D03 「오늘 세트의 문제 고르기」, 기획안 5-4). */
public final class QuestionPicker {

    public static final int FIRST_SET_MIN = 20;

    private QuestionPicker() {
    }

    /** 첫 세트만 20문제보다 적으면 20문제로 올린다 (D-100) */
    public static int requestedCount(int dailyCount, boolean firstSet) {
        return firstSet ? Math.max(FIRST_SET_MIN, dailyCount) : dailyCount;
    }

    /**
     * @param types 유형 목록의 순서대로. 푼 수와 묶음이 같으면 앞의 유형을 고른다
     * @param lowTypeIds 정답률이 낮은 유형을 낮은 것부터 2개까지. 비우면 적게 푼 유형부터만 고른다
     * @param random 같은 값을 넣으면 같은 결과가 나온다
     */
    public static TodayPicks pick(int requestedCount, int level, List<TypeRecord> types, List<Long> lowTypeIds,
            Collection<PickCandidate> candidates, RandomGenerator random) {
        Map<Long, List<PickCandidate>> stock = stockByType(types, candidates, level, random);
        if (lowTypeIds.size() > 2 || !stock.keySet().containsAll(lowTypeIds)) {
            throw new IllegalArgumentException("정답률이 낮은 유형이 2개를 넘거나 유형 목록에 없음: " + lowTypeIds);
        }
        Map<Long, Integer> counts = countByType(requestedCount, types, lowTypeIds, stock);

        List<TodayPicks.Pick> picks = new ArrayList<>();
        List<TodayPicks.Allocation> allocations = new ArrayList<>();
        for (TypeRecord type : types) {
            int count = counts.get(type.typeId());
            if (count > 0) {
                PickReason reason = lowTypeIds.contains(type.typeId()) ? PickReason.LOW_ACCURACY : PickReason.LESS_SOLVED;
                stock.get(type.typeId()).subList(0, count).forEach(question -> picks.add(new TodayPicks.Pick(question, reason)));
                allocations.add(new TodayPicks.Allocation(type.typeId(), count, reason, type.solved(), type.correct()));
            }
        }
        Collections.shuffle(picks, random);
        return new TodayPicks(List.copyOf(picks), List.copyOf(allocations));
    }

    /** 유형마다 먼저 고를 문제부터. 수준에 가까운 난이도가 먼저이고, 차이가 같으면 쉬운 쪽이다 (두 단계부터는 제안) */
    private static Map<Long, List<PickCandidate>> stockByType(
            List<TypeRecord> types, Collection<PickCandidate> candidates, int level, RandomGenerator random) {
        // 받은 순서가 달라도 같은 무작위 값이면 결과가 같도록 먼저 번호로 세운다
        List<PickCandidate> ordered = new ArrayList<>(candidates);
        ordered.sort(Comparator.comparingLong(PickCandidate::questionId));
        Collections.shuffle(ordered, random);
        ordered.sort(Comparator.comparingInt((PickCandidate question) -> Math.abs(question.difficulty() - level))
                .thenComparingInt(PickCandidate::difficulty));

        Map<Long, List<PickCandidate>> stock = new LinkedHashMap<>();
        types.forEach(type -> stock.put(type.typeId(), new ArrayList<>()));
        for (PickCandidate question : ordered) {
            List<PickCandidate> sameType = stock.get(question.typeId());
            if (sameType == null) {
                throw new IllegalArgumentException("유형 목록에 없는 유형: " + question.typeId());
            }
            sameType.add(question);
        }
        return stock;
    }

    private static Map<Long, Integer> countByType(
            int requestedCount, List<TypeRecord> types, List<Long> lowTypeIds, Map<Long, List<PickCandidate>> stock) {
        Map<Long, Integer> counts = new HashMap<>();
        types.forEach(type -> counts.put(type.typeId(), 0));

        int half = requestedCount / 2;
        for (int i = 0; i < lowTypeIds.size(); i++) {
            // 홀수면 앞(정답률이 더 낮은 쪽)에 하나를 더 준다
            int share = (half + lowTypeIds.size() - 1 - i) / lowTypeIds.size();
            counts.put(lowTypeIds.get(i), Math.min(share, stock.get(lowTypeIds.get(i)).size()));
        }

        int given = counts.values().stream().mapToInt(Integer::intValue).sum();
        for (; given < requestedCount; given++) {
            Map<String, Integer> groupCounts = new HashMap<>();
            types.forEach(type -> groupCounts.merge(type.groupCode(), counts.get(type.typeId()), Integer::sum));
            // 정답률이 낮은 유형은 다른 유형이 다 떨어졌을 때만 더 넣는다. min은 같으면 앞의 유형을 고른다
            TypeRecord next = types.stream()
                    .filter(type -> counts.get(type.typeId()) < stock.get(type.typeId()).size())
                    .min(Comparator.comparing((TypeRecord type) -> lowTypeIds.contains(type.typeId()))
                            .thenComparingInt(type -> type.totalSolved() + counts.get(type.typeId()))
                            .thenComparingInt(type -> groupCounts.get(type.groupCode())))
                    .orElse(null);
            if (next == null) {
                break;
            }
            counts.merge(next.typeId(), 1, Integer::sum);
        }
        return counts;
    }
}
