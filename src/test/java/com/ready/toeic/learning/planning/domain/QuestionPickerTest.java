package com.ready.toeic.learning.planning.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 기록과 문제는 모두 지어낸 것이다. 개수는 유형 목록의 순서(품사부터 관용표현까지)로 적는다. */
class QuestionPickerTest {

    static final long 품사 = 1, 문장구조 = 2, 시제 = 3, 준동사 = 4, 전치사 = 5, 접속사 = 6, 문맥어휘 = 7, 관용표현 = 8;
    static final int LEVEL = 3;
    static final int PLENTY = 50;

    final int[] totalSolved = new int[8];
    final int[] stock = {PLENTY, PLENTY, PLENTY, PLENTY, PLENTY, PLENTY, PLENTY, PLENTY};

    @ParameterizedTest(name = "하루 {0}문제, 첫 세트 {1} → {2}문제")
    @CsvSource({"10, true, 20", "20, true, 20", "30, true, 30", "10, false, 10", "20, false, 20", "30, false, 30"})
    @DisplayName("[D-100] 첫 세트만 20문제보다 적으면 20문제로 올린다")
    void 요청_문제_수(int dailyCount, boolean firstSet, int expected) {
        assertThat(QuestionPicker.requestedCount(dailyCount, firstSet)).isEqualTo(expected);
    }

    @Test
    @DisplayName("[D-063] 기록이 없는 20문제는 품사·시제·전치사·문맥 어휘 3개, 나머지 2개라 묶음마다 5문제다")
    void 첫_세트_20문제() {
        assertCounts(pick(20), 3, 2, 3, 2, 3, 2, 3, 2);
    }

    @Test
    @DisplayName("[D-100] 기록이 없는 30문제도 묶음마다 고르게 나눈다")
    void 첫_세트_30문제() {
        assertCounts(pick(30), 4, 4, 4, 4, 4, 3, 4, 3);
    }

    @Test
    @DisplayName("[D03] 첫 세트를 다 풀고 20문제를 더 고르면 유형마다 5문제가 된다")
    void 둘째_날까지_40문제() {
        solved(3, 2, 3, 2, 3, 2, 3, 2);
        assertCounts(pick(20), 2, 3, 2, 3, 2, 3, 2, 3);
    }

    @Test
    @DisplayName("[5-4] 낮은 유형이 전치사·시제면 20문제는 5·5·나머지 10이다")
    void 낮은_유형_두_개_20문제() {
        solved(5, 5, 5, 5, 5, 5, 5, 5);
        assertCounts(pick(20, 전치사, 시제), 2, 2, 5, 1, 5, 1, 2, 2);
    }

    @Test
    @DisplayName("[5-4] 10문제는 더 낮은 전치사 3, 시제 2, 나머지 5다. 낮은 순서가 바뀌면 개수도 바뀐다")
    void 낮은_유형_두_개_10문제() {
        assertCounts(pick(10, 전치사, 시제), 1, 1, 2, 1, 3, 0, 1, 1);
        assertCounts(pick(10, 시제, 전치사), 1, 1, 3, 0, 2, 1, 1, 1);
    }

    @Test
    @DisplayName("[5-4] 30문제의 절반 15는 8과 7로 나눈다")
    void 낮은_유형_두_개_30문제() {
        List<Integer> counts = counts(pick(30, 전치사, 시제));
        assertThat(counts.get(4)).isEqualTo(8);
        assertThat(counts.get(2)).isEqualTo(7);
        assertThat(sum(counts)).isEqualTo(30);
    }

    @Test
    @DisplayName("[5-4] 낮은 유형이 하나면 절반을 모두 준다. 다른 유형보다 적게 풀었어도 절반을 넘지 않는다")
    void 낮은_유형_한_개() {
        solved(30, 30, 30, 30, 5, 30, 30, 30);
        List<Integer> counts = counts(pick(20, 전치사));
        assertThat(counts.get(4)).isEqualTo(10);
        assertThat(sum(counts)).isEqualTo(20);
    }

    @Test
    @DisplayName("[5-4] 전치사가 2문제만 남으면 모자란 3문제는 시제가 아니라 나머지 유형에 준다")
    void 낮은_유형의_문제가_모자람() {
        stock[4] = 2;
        List<Integer> counts = counts(pick(20, 전치사, 시제));
        assertThat(counts.get(4)).isEqualTo(2);
        assertThat(counts.get(2)).isEqualTo(5);
        assertThat(sum(counts)).isEqualTo(20);
    }

    @Test
    @DisplayName("[D03] 다른 유형의 문제가 다 떨어졌을 때만 낮은 유형에서 더 넣는다")
    void 다른_유형이_떨어지면_낮은_유형에서_더() {
        Arrays.fill(stock, 1);
        stock[4] = PLENTY;
        assertCounts(pick(20, 전치사), 1, 1, 1, 1, 13, 1, 1, 1);
    }

    @Test
    @DisplayName("[5-4] 적게 푼 유형부터 준다. 이번 세트에 준 수도 더해 견준다")
    void 적게_푼_유형부터() {
        solved(10, 10, 10, 10, 10, 10, 7, 9);
        assertCounts(pick(5), 1, 0, 0, 0, 0, 0, 3, 1);
    }

    @Test
    @DisplayName("[D03] 적게 푼 유형은 최근 20문제가 아니라 지금까지 푼 수로 견주고, 추천 이유에는 정답률을 계산한 수를 남긴다")
    void 스무_문제를_넘게_푼_유형() {
        solved(30, 21, 30, 30, 30, 30, 30, 30);
        assertThat(pick(1).allocations())
                .containsExactly(new TodayPicks.Allocation(문장구조, 1, PickReason.LESS_SOLVED, 20, 8));
    }

    @Test
    @DisplayName("[D-063] 푼 수가 같으면 이번 세트에 적게 담긴 묶음의 유형이 목록 순서보다 먼저다. 낮은 유형에 준 수도 묶음에 센다")
    void 푼_수가_같으면_적게_담긴_묶음부터() {
        // 절반 3문제가 품사(TG01)에 들어가므로 같은 묶음의 문장 구조는 뒤로 밀린다
        assertCounts(pick(6, 품사), 3, 0, 1, 0, 1, 0, 1, 0);
    }

    @Test
    @DisplayName("[D-063] 묶음은 지금까지 푼 수가 아니라 이번 세트에 담긴 수로 견준다")
    void 묶음은_이번_세트만_센다() {
        solved(5, 9, 5, 5, 5, 5, 5, 5);
        assertCounts(pick(1), 1, 0, 0, 0, 0, 0, 0, 0);
    }

    @Test
    @DisplayName("[D03] 절반의 나머지는 버린다")
    void 절반은_버림() {
        assertThat(counts(pick(5, 전치사)).get(4)).isEqualTo(2);
    }

    @Test
    @DisplayName("[D03] 문제가 없는 유형은 건너뛰고 추천 이유에도 없다")
    void 빈_유형은_건너뜀() {
        stock[0] = 0;
        TodayPicks today = pick(20);
        assertThat(sum(counts(today))).isEqualTo(20);
        assertThat(today.allocations()).extracting(TodayPicks.Allocation::typeId).hasSize(7).doesNotContain(품사);
    }

    @ParameterizedTest(name = "남은 문제 {0}개")
    @CsvSource({"0", "4"})
    @DisplayName("[5-4] 전체가 모자라면 있는 만큼만 고른다")
    void 전체가_모자람(int left) {
        Arrays.fill(stock, 0);
        stock[6] = left;
        TodayPicks today = pick(20, 전치사, 시제);
        assertThat(today.picks()).hasSize(left);
        assertThat(sum(counts(today))).isEqualTo(left);
    }

    @ParameterizedTest(name = "수준 {0} → 난이도 {1}")
    @CsvSource({"1, 12345", "2, 21345", "3, 32415", "4, 43521", "5, 54321"})
    @DisplayName("[5-4] 지금 수준, 한 단계 아래, 한 단계 위, 더 먼 난이도 순서다. 1과 5가 똑같이 멀면 쉬운 1부터다 (제안)")
    void 난이도_순서(int level, String order) {
        List<PickCandidate> oneEach = IntStream.rangeClosed(1, 5)
                .mapToObj(difficulty -> new PickCandidate(difficulty, 전치사, difficulty, null)).toList();
        for (int n = 1; n <= 5; n++) {
            TodayPicks today = QuestionPicker.pick(n, level, types(), List.of(), oneEach, new Random(n));
            assertThat(today.picks()).extracting(pick -> pick.question().difficulty())
                    .containsExactlyInAnyOrderElementsOf(order.substring(0, n).chars().mapToObj(c -> c - '0').toList());
        }
    }

    @Test
    @DisplayName("[D03] 수준이 4인데 문제가 모두 난이도 3이어도 유형별 개수는 그대로다")
    void 다른_난이도를_먼저_쓴다() {
        assertCounts(QuestionPicker.pick(20, 4, types(), List.of(), candidates(), new Random(1)), 3, 2, 3, 2, 3, 2, 3, 2);
    }

    @Test
    @DisplayName("[5-4] 한 유형만 수준에서 먼 문제뿐이어도 다른 유형으로 넘기지 않는다")
    void 난이도가_멀어도_유형별_개수는_그대로() {
        List<PickCandidate> questions = candidates().stream().map(question -> question.typeId() == 품사
                ? new PickCandidate(question.questionId(), 품사, 1, null) : question).toList();
        assertCounts(QuestionPicker.pick(20, LEVEL, types(), List.of(), questions, new Random(1)), 3, 2, 3, 2, 3, 2, 3, 2);
    }

    @Test
    @DisplayName("[개발규칙 2] 같은 무작위 값이면 후보를 받은 순서가 달라도 같은 결과다. 값이 다르면 문제와 순서가 바뀐다")
    void 무작위_값() {
        List<PickCandidate> reversed = candidates().reversed();
        TodayPicks today = QuestionPicker.pick(20, LEVEL, types(), List.of(), candidates(), new Random(7));
        assertThat(QuestionPicker.pick(20, LEVEL, types(), List.of(), reversed, new Random(7))).isEqualTo(today);

        TodayPicks other = QuestionPicker.pick(20, LEVEL, types(), List.of(), candidates(), new Random(8));
        assertThat(ids(other)).isNotEqualTo(ids(today));
        assertThat(ids(other).stream().sorted().toList()).isNotEqualTo(ids(today).stream().sorted().toList());
    }

    @Test
    @DisplayName("[D03] 문제의 순서를 섞는다.")
    void 순서를_섞는다() {
        List<Long> typeOrder = pick(20).picks().stream().map(pick -> pick.question().typeId()).toList();
        assertThat(typeOrder).isNotEqualTo(typeOrder.stream().sorted().toList());
    }

    @Test
    @DisplayName("[D03] 고른 문제가 같아도 무작위 값이 다르면 순서가 다르다")
    void 순서도_무작위_값을_따른다() {
        Arrays.fill(stock, 1);
        List<Long> seven = ids(QuestionPicker.pick(8, LEVEL, types(), List.of(), candidates(), new Random(7)));
        List<Long> eight = ids(QuestionPicker.pick(8, LEVEL, types(), List.of(), candidates(), new Random(8)));
        assertThat(seven).containsExactlyInAnyOrderElementsOf(eight).isNotEqualTo(eight);
    }

    @Test
    @DisplayName("[D03] 추천 이유는 유형의 기록과 넣은 수이고, 넣은 수의 합은 문제 수와 같다. 문제의 이유는 유형의 이유와 같다")
    void 추천_이유() {
        solved(25, 5, 5, 5, 5, 5, 5, 5);
        TodayPicks today = pick(20, 전치사);
        assertThat(today.allocations())
                .contains(new TodayPicks.Allocation(전치사, 10, PickReason.LOW_ACCURACY, 5, 2))
                .filteredOn(allocation -> allocation.typeId() != 전치사)
                .isNotEmpty().allMatch(allocation -> allocation.reason() == PickReason.LESS_SOLVED);
        assertThat(sum(counts(today))).isEqualTo(today.picks().size()).isEqualTo(20);
        assertThat(ids(today)).doesNotHaveDuplicates();
        assertThat(today.picks()).allMatch(pick -> pick.reason()
                == (pick.question().typeId() == 전치사 ? PickReason.LOW_ACCURACY : PickReason.LESS_SOLVED));
    }

    @Test
    @DisplayName("받은 유형, 난이도, 개념을 바꾸지 않고 그대로 돌려준다")
    void 받은_값을_그대로() {
        PickCandidate question = new PickCandidate(99, 접속사, 5, 12L);
        assertThat(QuestionPicker.pick(20, LEVEL, types(), List.of(), List.of(question), new Random(1)).picks())
                .containsExactly(new TodayPicks.Pick(question, PickReason.LESS_SOLVED));
    }

    @Test
    @DisplayName("유형 목록에 없는 유형이 오거나 낮은 유형이 2개를 넘으면 멈춘다")
    void 잘못된_입력() {
        List<PickCandidate> part6 = List.of(new PickCandidate(1, 9, 3, null));
        assertThatThrownBy(() -> QuestionPicker.pick(20, LEVEL, types(), List.of(), part6, new Random(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> pick(20, 9)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> pick(20, 품사, 시제, 전치사)).isInstanceOf(IllegalArgumentException.class);
    }

    private TodayPicks pick(int requestedCount, long... lowTypeIds) {
        return QuestionPicker.pick(requestedCount, LEVEL, types(), LongStream.of(lowTypeIds).boxed().toList(), candidates(), new Random(1));
    }

    private void solved(int... counts) {
        System.arraycopy(counts, 0, totalSolved, 0, counts.length);
    }

    private List<TypeRecord> types() {
        return IntStream.range(0, 8).mapToObj(i -> {
            int solved = Math.min(20, totalSolved[i]);
            return new TypeRecord(i + 1, "TG0" + (i / 2 + 1), solved, solved * 2 / 5, totalSolved[i]);
        }).toList();
    }

    /** 유형마다 stock개. 난이도는 모두 3이다 */
    private List<PickCandidate> candidates() {
        List<PickCandidate> all = new ArrayList<>();
        for (int type = 0; type < 8; type++) {
            for (int n = 0; n < stock[type]; n++) {
                all.add(new PickCandidate((type + 1) * 1000L + n, type + 1, 3, null));
            }
        }
        return all;
    }

    private static List<Integer> counts(TodayPicks today) {
        return LongStream.rangeClosed(1, 8).mapToObj(typeId -> today.allocations().stream()
                .filter(allocation -> allocation.typeId() == typeId).mapToInt(TodayPicks.Allocation::count).sum()).toList();
    }

    /** 추천 이유의 개수와 실제로 고른 문제를 함께 견준다 */
    private static void assertCounts(TodayPicks today, Integer... expected) {
        assertThat(counts(today)).containsExactly(expected);
        assertThat(LongStream.rangeClosed(1, 8).mapToObj(typeId -> (int) today.picks().stream()
                .filter(pick -> pick.question().typeId() == typeId).count())).containsExactly(expected);
    }

    private static List<Long> ids(TodayPicks today) {
        return today.picks().stream().map(pick -> pick.question().questionId()).toList();
    }

    private static int sum(List<Integer> counts) {
        return counts.stream().mapToInt(Integer::intValue).sum();
    }
}
