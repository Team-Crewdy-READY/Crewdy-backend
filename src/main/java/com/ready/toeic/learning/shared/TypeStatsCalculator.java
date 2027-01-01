package com.ready.toeic.learning.shared;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.TreeMap;

/** 유형 통계를 계산하는 한 곳 (docs의 D03 「유형 통계」, 기획안 5-3, 5-7). */
public final class TypeStatsCalculator {

    /** 5 · 10 · 20 · 70%는 시작 값이고 파일럿에서 다시 본다 (기획안 5-3) */
    public static final int MIN_SOLVED = 5;
    public static final int WEAK_MIN_SOLVED = 10;
    public static final int RECENT_LIMIT = 20;
    public static final int LOW_PERCENT = 70;
    public static final int PICK_LIMIT = 2;
    /** 정답률이 낮은 유형과 약한 유형을 고르는 파트 (D-102) */
    public static final int FOCUS_PART = 5;

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final Comparator<FirstAnswer> RECENT_FIRST =
            Comparator.comparing(FirstAnswer::answeredAt).thenComparingLong(FirstAnswer::id).reversed();
    /** 정답률은 나누지 않고 곱해서 견준다. 같으면 많이 푼 유형이 먼저다 */
    private static final Comparator<TypeStats.Type> LOWEST_FIRST =
            ((Comparator<TypeStats.Type>) (a, b) -> Integer.compare(a.correct() * b.solved(), b.correct() * a.solved()))
                    .thenComparing(Comparator.comparingInt(TypeStats.Type::solved).reversed());

    private TypeStatsCalculator() {
    }

    /**
     * @param types 유형 목록의 순서대로. 정답률과 푼 수가 같으면 앞의 유형을 고른다
     * @param asOf 이 시각 전의 풀이만 쓴다
     */
    public static TypeStats calculate(Collection<FirstAnswer> answers, List<QuestionType> types, Instant asOf) {
        Map<Long, List<FirstAnswer>> now = countedByType(answers, types, asOf);
        Map<Long, List<FirstAnswer>> lastWeek = countedByType(answers, types, weekStart(asOf));

        List<TypeStats.Type> stats = types.stream()
                .map(type -> typeStats(type, now.get(type.typeId()), lastWeek.get(type.typeId())))
                .toList();
        return new TypeStats(stats, groupStats(types, stats), lowest(stats, MIN_SOLVED), lowest(stats, WEAK_MIN_SOLVED));
    }

    /** 기준 시각 전의 숨기지 않은 풀이를 유형마다 최근 것부터 */
    private static Map<Long, List<FirstAnswer>> countedByType(
            Collection<FirstAnswer> answers, List<QuestionType> types, Instant asOf) {
        Map<Long, List<FirstAnswer>> byType = new LinkedHashMap<>();
        types.forEach(type -> byType.put(type.typeId(), new ArrayList<>()));
        for (FirstAnswer answer : answers) {
            List<FirstAnswer> sameType = byType.get(answer.typeId());
            if (sameType == null) {
                throw new IllegalArgumentException("유형 목록에 없는 유형: " + answer.typeId());
            }
            if (!answer.hidden() && answer.answeredAt().isBefore(asOf)) {
                sameType.add(answer);
            }
        }
        byType.values().forEach(sameType -> sameType.sort(RECENT_FIRST));
        return byType;
    }

    private static TypeStats.Type typeStats(QuestionType type, List<FirstAnswer> now, List<FirstAnswer> lastWeek) {
        List<FirstAnswer> recent = recent(now);
        int solved = recent.size();
        int correct = correct(recent);
        Integer accuracy = accuracy(correct, solved);
        Integer before = accuracy(correct(recent(lastWeek)), recent(lastWeek).size());
        // 화면의 두 숫자를 뺀 값과 같도록 반올림한 값끼리 뺀다 (기획안 5-7)
        Integer change = accuracy == null || before == null ? null : Integer.valueOf(accuracy - before);
        boolean checkMore = solved >= MIN_SOLVED && solved < WEAK_MIN_SOLVED && isLow(correct, solved);

        Map<String, Integer> causes = new TreeMap<>();
        recent.stream().filter(answer -> answer.cause() != null).forEach(answer -> causes.merge(answer.cause(), 1, Integer::sum));
        return new TypeStats.Type(type.typeId(), type.part(), solved, correct, accuracy, change, checkMore,
                now.size(), averageElapsedMs(type, recent), Collections.unmodifiableMap(causes));
    }

    private static List<TypeStats.Group> groupStats(List<QuestionType> types, List<TypeStats.Type> stats) {
        Map<String, int[]> sums = new LinkedHashMap<>();
        for (int i = 0; i < types.size(); i++) {
            if (types.get(i).groupCode() != null) {
                int[] sum = sums.computeIfAbsent(types.get(i).groupCode(), code -> new int[2]);
                sum[0] += stats.get(i).solved();
                sum[1] += stats.get(i).correct();
            }
        }
        return sums.entrySet().stream()
                .map(e -> new TypeStats.Group(e.getKey(), e.getValue()[0], e.getValue()[1], accuracy(e.getValue()[1], e.getValue()[0])))
                .toList();
    }

    private static List<Long> lowest(List<TypeStats.Type> stats, int minSolved) {
        return stats.stream()
                .filter(type -> type.part() == FOCUS_PART && type.solved() >= minSolved && isLow(type.correct(), type.solved()))
                .sorted(LOWEST_FIRST)
                .limit(PICK_LIMIT)
                .map(TypeStats.Type::typeId)
                .toList();
    }

    private static List<FirstAnswer> recent(List<FirstAnswer> sorted) {
        return sorted.subList(0, Math.min(RECENT_LIMIT, sorted.size()));
    }

    private static int correct(List<FirstAnswer> answers) {
        return (int) answers.stream().filter(FirstAnswer::correct).count();
    }

    private static Integer accuracy(int correct, int solved) {
        return solved < MIN_SOLVED ? null : Integer.valueOf((int) Math.round(100.0 * correct / solved));
    }

    /** 반올림하지 않고 견준다 (기획안 5-3) */
    private static boolean isLow(int correct, int solved) {
        return correct * 100 < LOW_PERCENT * solved;
    }

    private static Long averageElapsedMs(QuestionType type, List<FirstAnswer> recent) {
        if (type.part() != FOCUS_PART) {
            return null;
        }
        OptionalDouble average = recent.stream().filter(answer -> answer.elapsedMs() != null)
                .mapToLong(FirstAnswer::elapsedMs).average();
        return average.isPresent() ? Long.valueOf(Math.round(average.getAsDouble())) : null;
    }

    private static Instant weekStart(Instant at) {
        return LocalDate.ofInstant(at, SEOUL).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .atStartOfDay(SEOUL).toInstant();
    }
}
