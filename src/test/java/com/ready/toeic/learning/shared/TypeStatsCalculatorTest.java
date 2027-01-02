package com.ready.toeic.learning.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 기록은 모두 지어낸 것이다. 2027-01-11은 월요일이다. 결과는 한 글자가 한 문제이고 O는 맞힘, D는 "모르겠어요"다. */
class TypeStatsCalculatorTest {

    static final long 품사 = 1, 문장구조 = 2, 시제 = 3, 준동사 = 4, 전치사 = 5, 접속사 = 6, 문맥어휘 = 7, 관용표현 = 8, 파트6 = 9, 파트7 = 10;
    static final List<QuestionType> TYPES = List.of(
            new QuestionType(품사, 5, "TG01"), new QuestionType(문장구조, 5, "TG01"),
            new QuestionType(시제, 5, "TG02"), new QuestionType(준동사, 5, "TG02"),
            new QuestionType(전치사, 5, "TG03"), new QuestionType(접속사, 5, "TG03"),
            new QuestionType(문맥어휘, 5, "TG04"), new QuestionType(관용표현, 5, "TG04"),
            new QuestionType(파트6, 6, null), new QuestionType(파트7, 7, null));
    static final Map<Character, String> CAUSES = Map.of(
            'T', "TRAP", 'V', "VOCA", 'G', "GRAMMAR", 'R', "RUSHED", 'C', "CONCEPT", 'U', "UNKNOWN");

    static final Instant LAST_WEEK = kst("2027-01-08T20:00");
    static final Instant MONDAY = kst("2027-01-11T00:00");
    static final Instant THIS_WEEK = kst("2027-01-12T20:00");
    static final Instant NOW = kst("2027-01-13T09:00");

    final List<FirstAnswer> answers = new ArrayList<>();

    @ParameterizedTest(name = "{0}문제 중 {1}개 → 정답률 {2}, 낮은 유형 {3}, 약한 유형 {4}, 더 확인 {5}")
    @CsvSource({
            "4, 0, , false, false, false",
            "5, 3, 60, true, false, true",
            "5, 4, 80, false, false, false",
            "9, 4, 44, true, false, true",
            "10, 4, 40, true, true, false",
            "10, 7, 70, false, false, false",
            "20, 13, 65, true, true, false"})
    @DisplayName("[D-045, 5-3] 정답률은 5문제부터, 약한 유형은 10문제부터이고 70%는 낮은 유형이 아니다")
    void 푼_수와_70퍼센트의_경계(int solved, int correct, Integer accuracy, boolean low, boolean weak, boolean checkMore) {
        add(전치사, THIS_WEEK, "O".repeat(correct) + "T".repeat(solved - correct));
        TypeStats stats = stats();
        assertThat(type(stats, 전치사)).extracting(TypeStats.Type::solved, TypeStats.Type::accuracy, TypeStats.Type::checkMore)
                .containsExactly(solved, accuracy, checkMore);
        assertThat(stats.lowTypeIds().contains(전치사)).isEqualTo(low);
        assertThat(stats.weakTypeIds().contains(전치사)).isEqualTo(weak);
    }

    @Test
    @DisplayName("[5-3] 순서는 반올림하기 전의 값으로 정한다. 7/11과 9/14는 둘 다 64%로 보인다")
    void 반올림한_값으로_순서를_정하지_않는다() {
        add(품사, THIS_WEEK, "OOOOOOOOOTTTTT");
        add(시제, THIS_WEEK, "OOOOOOOTTTT");
        TypeStats stats = stats();
        assertThat(type(stats, 품사).accuracy()).isEqualTo(64);
        assertThat(type(stats, 시제).accuracy()).isEqualTo(64);
        assertThat(stats.lowTypeIds()).containsExactly(시제, 품사);
    }

    @Test
    @DisplayName("[5-3] 낮은 유형은 5문제부터, 약한 유형은 10문제부터 따로 2개를 고른다")
    void 두_목록을_따로_고른다() {
        add(전치사, THIS_WEEK, "OOOOTTTTTT");
        add(시제, THIS_WEEK, "OOOTTT");
        add(접속사, THIS_WEEK, "OOOOOOTTTT");
        add(품사, THIS_WEEK, "OOOOOOOTTT");
        TypeStats stats = stats();
        assertThat(stats.lowTypeIds()).containsExactly(전치사, 시제);
        assertThat(stats.weakTypeIds()).containsExactly(전치사, 접속사);
        assertThat(type(stats, 시제).checkMore()).isTrue();
    }

    @Test
    @DisplayName("[5-3] 정답률이 같으면 많이 푼 유형, 그다음 유형 목록의 순서다")
    void 동점의_순서() {
        add(관용표현, THIS_WEEK, "OOOOOTTTTT");
        add(접속사, THIS_WEEK, "OOOTTT");
        add(시제, THIS_WEEK, "OOOTTT");
        assertThat(stats().lowTypeIds()).containsExactly(관용표현, 시제);
    }

    @Test
    @DisplayName("[5-3] 마지막 동점은 유형 번호가 아니라 받은 목록의 순서다")
    void 동점이면_목록의_순서다() {
        add(품사, THIS_WEEK, "OOOTT");
        add(시제, THIS_WEEK, "OOOTT");
        add(접속사, THIS_WEEK, "OOOTT");
        assertThat(TypeStatsCalculator.calculate(answers, TYPES.reversed(), NOW).lowTypeIds()).containsExactly(접속사, 시제);
    }

    @Test
    @DisplayName("[D-102] Part 6·7의 유형은 많이 틀려도 낮은 유형과 약한 유형에 넣지 않는다")
    void 파트_5에서만_고른다() {
        add(파트6, THIS_WEEK, "TTTTTTTTTT");
        add(파트7, THIS_WEEK, "TTTTTTTTTT");
        add(전치사, THIS_WEEK, "OOOOOOTTTT");
        TypeStats stats = stats();
        assertThat(type(stats, 파트6).accuracy()).isZero();
        assertThat(stats.lowTypeIds()).containsExactly(전치사);
        assertThat(stats.weakTypeIds()).containsExactly(전치사);
    }

    @Test
    @DisplayName("[5-3] 21번째로 오래된 풀이는 정답률에서 빼고 전체 푼 수에는 넣는다")
    void 최근_20개만_쓴다() {
        add(시제, LAST_WEEK, "T");
        add(시제, THIS_WEEK, "O".repeat(20));
        assertThat(type(stats(), 시제))
                .extracting(TypeStats.Type::solved, TypeStats.Type::correct, TypeStats.Type::accuracy, TypeStats.Type::totalSolved)
                .containsExactly(20, 20, 100, 21);
        assertThat(type(stats(), 시제).causeCounts()).isEmpty();
    }

    @Test
    @DisplayName("[5-3] 시각이 같으면 기록 번호가 큰 것이 최근이고 넣은 순서와 상관없다")
    void 같은_시각이면_번호가_큰_것이_먼저다() {
        add(시제, THIS_WEEK, "T" + "O".repeat(20));
        assertThat(type(stats(), 시제).correct()).isEqualTo(20);
        Collections.reverse(answers);
        assertThat(type(stats(), 시제).correct()).isEqualTo(20);
    }

    @Test
    @DisplayName("[5-3] 번호가 커도 답을 낸 시각이 오래됐으면 오래된 풀이다")
    void 번호보다_시각이_먼저다() {
        add(시제, THIS_WEEK, "O".repeat(20));
        add(시제, LAST_WEEK, "T");
        assertThat(type(stats(), 시제).correct()).isEqualTo(20);
    }

    @Test
    @DisplayName("[5-8] 숨긴 문제는 빼고 다시 공개하면 다시 센다")
    void 숨긴_문제와_다시_공개한_문제() {
        add(품사, THIS_WEEK, "OOOOT");
        hide(answers.getLast().id(), true);
        assertThat(type(stats(), 품사))
                .extracting(TypeStats.Type::solved, TypeStats.Type::accuracy, TypeStats.Type::totalSolved).containsExactly(4, null, 4);
        hide(answers.getLast().id(), false);
        assertThat(type(stats(), 품사))
                .extracting(TypeStats.Type::solved, TypeStats.Type::accuracy, TypeStats.Type::totalSolved).containsExactly(5, 80, 5);
    }

    @Test
    @DisplayName("[5-3] 숨긴 문제를 먼저 빼고 20개를 고른다")
    void 숨긴_자리는_더_오래된_풀이로_채운다() {
        add(시제, LAST_WEEK, "T");
        add(시제, THIS_WEEK, "O".repeat(20));
        hide(answers.getLast().id(), true);
        assertThat(type(stats(), 시제)).extracting(TypeStats.Type::solved, TypeStats.Type::correct).containsExactly(20, 19);
    }

    @Test
    @DisplayName("[D-047] \"모르겠어요\"는 틀린 것으로 세고 원인에는 넣지 않는다")
    void 모르겠어요는_틀림이다() {
        add(전치사, THIS_WEEK, "OTTVD");
        TypeStats.Type stats = type(stats(), 전치사);
        assertThat(stats.accuracy()).isEqualTo(20);
        assertThat(stats.causeCounts()).isEqualTo(Map.of("TRAP", 2, "VOCA", 1));
    }

    @Test
    @DisplayName("[5-7] 지난주와의 차이는 숨긴 문제를 양쪽에서 빼고 반올림한 뒤 뺀다. 4/8 → 9/13은 +19다")
    void 지난주와의_차이() {
        add(접속사, LAST_WEEK, "OOOOTTTTTT");
        hide(answers.get(8).id(), true);
        hide(answers.get(9).id(), true);
        add(접속사, THIS_WEEK, "OOOOO");
        assertThat(type(stats(), 접속사)).extracting(TypeStats.Type::accuracy, TypeStats.Type::change).containsExactly(69, 19);
    }

    @Test
    @DisplayName("[5-7] 5/7 → 7/11은 71%와 64%라서 -7이다. 나중에 반올림하면 -8이 된다")
    void 먼저_반올림한_뒤_뺀다() {
        add(접속사, LAST_WEEK, "OOOOOTT");
        add(접속사, THIS_WEEK, "OOTT");
        assertThat(type(stats(), 접속사)).extracting(TypeStats.Type::accuracy, TypeStats.Type::change).containsExactly(64, -7);
    }

    @Test
    @DisplayName("[D03] 지난주의 정답률도 그때의 최근 20개로 계산한다")
    void 지난주도_최근_20개만_쓴다() {
        add(접속사, LAST_WEEK, "T".repeat(5) + "O".repeat(20));
        add(접속사, THIS_WEEK, "T".repeat(20));
        assertThat(type(stats(), 접속사).change()).isEqualTo(-100);
    }

    @Test
    @DisplayName("[D03] 지난주의 정답률에는 지난주보다 오래된 풀이도 들어간다")
    void 지난주보다_오래된_풀이도_센다() {
        add(접속사, LAST_WEEK.minus(Duration.ofDays(7)), "TTTTT");
        add(접속사, LAST_WEEK, "OOOOO");
        assertThat(type(stats(), 접속사).change()).isZero();
    }

    @ParameterizedTest(name = "지난주 {0}문제, 이번 주 {1}문제 → {2}")
    @CsvSource({"4, 5, ", "5, 0, 0", "5, 5, 0", "0, 4, "})
    @DisplayName("[5-7] 어느 한쪽이 5문제보다 적으면 차이가 없다")
    void 차이의_미산정(int before, int after, Integer change) {
        add(접속사, LAST_WEEK, "O".repeat(before));
        add(접속사, THIS_WEEK, "O".repeat(after));
        assertThat(type(stats(), 접속사).change()).isEqualTo(change);
    }

    @Test
    @DisplayName("[5-7] 한 주는 KST 월요일 00:00에 시작한다")
    void 월요일_0시의_경계() {
        add(접속사, MONDAY.minusSeconds(1), "OOOOO");
        add(접속사, MONDAY, "TTTTT");
        assertThat(type(stats(), 접속사)).extracting(TypeStats.Type::accuracy, TypeStats.Type::change).containsExactly(50, -50);
    }

    @ParameterizedTest(name = "기준 시각 {0} → 월요일 {1}")
    @CsvSource({"2027-01-11T00:00:01, 2027-01-11", "2027-01-11T08:59:59, 2027-01-11", "2027-01-10T23:59:59, 2027-01-04"})
    @DisplayName("[I08] 지난주와의 차이는 기준 시각이 든 주의 월요일 00:00(KST)과 견준다")
    void 기준_시각이_든_주(String asOf, String monday) {
        Instant start = kst(monday + "T00:00:00");
        add(접속사, start.minusSeconds(1), "OOOOO");
        add(접속사, start, "TTTTT");
        assertThat(type(TypeStatsCalculator.calculate(answers, TYPES, kst(asOf)), 접속사).change()).isEqualTo(-50);
    }

    @Test
    @DisplayName("[D03] 기준 시각과 같거나 뒤의 풀이는 쓰지 않는다")
    void 기준_시각_전만_쓴다() {
        add(접속사, NOW.minusMillis(1), "OOOOO");
        add(접속사, NOW, "T");
        add(접속사, NOW.plusSeconds(1), "T");
        assertThat(type(stats(), 접속사).totalSolved()).isEqualTo(5);
    }

    @ParameterizedTest(name = "시제 {0} + 준동사 {1} → {2}/{3} = {4}")
    @CsvSource({"OOT, OOTT, 4, 7, 57", "OO, OT, 3, 4, ", "OO, OTT, 3, 5, 60"})
    @DisplayName("[D-058] 묶음은 5문제가 안 되는 유형도 더하고, 합이 5문제보다 적으면 정답률이 없다")
    void 묶음의_정답률(String tense, String verbal, int correct, int solved, Integer accuracy) {
        add(시제, THIS_WEEK, tense);
        add(준동사, THIS_WEEK, verbal);
        assertThat(stats().groups()).contains(new TypeStats.Group("TG02", solved, correct, accuracy));
    }

    @Test
    @DisplayName("[5-7] 묶음도 유형마다 최근 20개까지만 더한다")
    void 묶음도_최근_20개만_쓴다() {
        add(시제, LAST_WEEK, "TTTTT");
        add(시제, THIS_WEEK, "O".repeat(20));
        add(준동사, THIS_WEEK, "T");
        assertThat(stats().groups()).contains(new TypeStats.Group("TG02", 21, 20, 95));
    }

    @Test
    @DisplayName("[D-103] 평균 시간은 잰 것만 쓰고, 잰 것이 없거나 Part 5가 아니면 없다")
    void 평균_시간() {
        answers.add(new FirstAnswer(1, 품사, THIS_WEEK, true, false, 10_000L, null));
        answers.add(new FirstAnswer(2, 품사, THIS_WEEK, true, false, 20_001L, null));
        answers.add(new FirstAnswer(3, 품사, THIS_WEEK, true, false, null, null));
        answers.add(new FirstAnswer(4, 시제, THIS_WEEK, true, false, null, null));
        answers.add(new FirstAnswer(5, 파트6, THIS_WEEK, true, false, 10_000L, null));
        assertThat(type(stats(), 품사).averageElapsedMs()).isEqualTo(15_001L);
        assertThat(type(stats(), 시제).averageElapsedMs()).isNull();
        assertThat(type(stats(), 파트6).averageElapsedMs()).isNull();
    }

    @Test
    @DisplayName("[I08] 평균 시간도 최근 20개까지만 쓴다")
    void 평균_시간도_최근_20개만_쓴다() {
        answers.add(new FirstAnswer(1, 품사, LAST_WEEK, true, false, 100_000L, null));
        for (long id = 2; id <= 21; id++) {
            answers.add(new FirstAnswer(id, 품사, THIS_WEEK, true, false, 10_000L, null));
        }
        assertThat(type(stats(), 품사).averageElapsedMs()).isEqualTo(10_000L);
    }

    @Test
    @DisplayName("[5-3] 기록이 없으면 유형마다 0문제이고 아무것도 고르지 않는다")
    void 기록이_없다() {
        TypeStats stats = stats();
        assertThat(stats.types()).hasSize(TYPES.size()).allSatisfy(type -> {
            assertThat(type.solved()).isZero();
            assertThat(type.accuracy()).isNull();
        });
        assertThat(stats.lowTypeIds()).isEmpty();
        assertThat(stats.weakTypeIds()).isEmpty();
    }

    @Test
    @DisplayName("[#165] 유형 목록에 없는 유형은 조용히 빼지 않고 거절한다")
    void 목록에_없는_유형이면_거절한다() {
        add(99, THIS_WEEK, "O");
        assertThatThrownBy(this::stats).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[가상데이터 6-2] L2의 유형별 정답률, 지난주와의 차이, 묶음")
    void 가상데이터_L2와_같다() {
        day("2027-01-07", "OOT", "OO", "OTR", "OO", "TOD", "OT", "OVO", "OO");
        day("2027-01-08", "OO", "OUO", "OG", "OOT", "TO", "OOU", "OO", "OVO");
        day("2027-01-11", "OU", "OO", "OOOOO", "O", "ODTOU", "U", "OO", "OO");
        hide(52, true); // Q152
        day("2027-01-12", "OO", "OO", "", "OO", "CTO", "TOU", "O", "O");
        add(시제, kst("2027-01-12T21:00"), "OOOROOOTOO");
        assertThat(answers).hasSize(84);
        TypeStats stats = stats();

        assertThat(stats.types().subList(0, 8))
                .extracting(TypeStats.Type::typeId, TypeStats.Type::solved, TypeStats.Type::correct, TypeStats.Type::accuracy,
                        TypeStats.Type::change, TypeStats.Type::checkMore)
                .containsExactly(
                        tuple(품사, 9, 7, 78, -2, false),
                        tuple(문장구조, 9, 8, 89, 9, false),
                        tuple(시제, 20, 15, 75, 35, false),
                        tuple(준동사, 8, 7, 88, 8, false),
                        tuple(전치사, 12, 5, 42, 2, false),
                        tuple(접속사, 9, 4, 44, -16, true),
                        tuple(문맥어휘, 8, 7, 88, 8, false),
                        tuple(관용표현, 8, 7, 88, 8, false));
        assertThat(stats.weakTypeIds()).containsExactly(전치사);
        assertThat(stats.lowTypeIds()).containsExactly(전치사, 접속사);
        assertThat(stats.groups()).containsExactly(
                new TypeStats.Group("TG01", 18, 15, 83), new TypeStats.Group("TG02", 28, 22, 79),
                new TypeStats.Group("TG03", 21, 9, 43), new TypeStats.Group("TG04", 16, 14, 88));
        assertThat(type(stats, 전치사).causeCounts()).containsEntry("TRAP", 4);
        assertThat(type(stats, 접속사).causeCounts()).containsEntry("UNKNOWN", 3);
    }

    @Test
    @DisplayName("[가상데이터 6-2] L3는 지난주 기록이 없어 차이가 없고 약한 유형도 없다")
    void 가상데이터_L3와_같다() {
        day("2027-01-11", "OOT", "OU", "OOO", "OO", "OOR", "OO", "OVO", "OO");
        day("2027-01-12", "OO", "OOG", "OT", "OOO", "OO", "ODO", "VO", "OOO");
        TypeStats stats = stats();
        assertThat(stats.types().subList(0, 8)).extracting(TypeStats.Type::accuracy).containsExactly(80, 60, 80, 100, 80, 80, 60, 100);
        assertThat(stats.types()).extracting(TypeStats.Type::change).containsOnlyNulls();
        assertThat(stats.types()).filteredOn(TypeStats.Type::checkMore).extracting(TypeStats.Type::typeId).containsExactly(문장구조, 문맥어휘);
        assertThat(stats.weakTypeIds()).isEmpty();
        assertThat(stats.groups()).extracting(TypeStats.Group::accuracy).containsExactly(70, 90, 80, 80);
    }

    private TypeStats stats() {
        return TypeStatsCalculator.calculate(answers, TYPES, NOW);
    }

    private static TypeStats.Type type(TypeStats stats, long typeId) {
        return stats.types().stream().filter(type -> type.typeId() == typeId).findFirst().orElseThrow();
    }

    /** 표의 한 줄. 유형 목록의 순서대로 넣는다 */
    private void day(String date, String... results) {
        for (int i = 0; i < results.length; i++) {
            add(TYPES.get(i).typeId(), kst(date + "T20:00"), results[i]);
        }
    }

    private void add(long typeId, Instant at, String results) {
        for (char result : results.toCharArray()) {
            answers.add(new FirstAnswer(answers.size() + 1L, typeId, at, result == 'O', false, null, CAUSES.get(result)));
        }
    }

    private void hide(long id, boolean hidden) {
        answers.replaceAll(a -> a.id() == id
                ? new FirstAnswer(a.id(), a.typeId(), a.answeredAt(), a.correct(), hidden, a.elapsedMs(), a.cause()) : a);
    }

    private static Instant kst(String at) {
        return LocalDateTime.parse(at).atZone(ZoneId.of("Asia/Seoul")).toInstant();
    }
}
