package com.ready.toeic.learning.practice.application.usecase;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** 세트와 수준 (docs의 M1_도메인_내부_인터페이스 I03, I04). day는 한국 날짜다. */
public interface StudySetUseCase {

    Optional<TodaySet> findToday(long userId, LocalDate day);

    /** 저장된 지금 수준. 그 파트의 세트를 만든 적이 없으면 비어 있다 */
    Optional<Integer> getLevel(long userId, LocalDate day, int part);

    /** 목표 점수로 구한 처음 수준. 저장하지 않는다 */
    int initialLevel(Integer targetScore);

    /** 새로 고를 때 뺄 문제: 푼 문제, 그날 세트의 문제, 복습이 있는 문제(끝난 것 포함), 남은 복습에서 이어진 새 문제 */
    Set<Long> findUsedQuestionIds(long userId, LocalDate day);

    /**
     * 오늘 세트를 저장한다. 이미 있으면 저장하지 않고 그 세트를 준다. 그 파트의 첫 세트면 처음 수준도 저장한다.
     * <p>부르는 쪽의 트랜잭션 안에서만 돈다. <b>그 트랜잭션은 다른 것을 읽기 전에 계정 행부터 잠근다.</b>
     * 먼저 읽으면 그 사이에 저장된 세트가 보이지 않아 UNIQUE에 걸려 실패한다.
     *
     * @param picks 푸는 순서대로. 비어 있어도 세트를 저장한다
     * @param allocations count의 합이 picks의 수와 같다
     */
    TodaySet openToday(long userId, LocalDate day, int part, Integer targetScore, int requestedCount,
            List<QuestionPick> picks, List<Allocation> allocations, String ruleVersion);
}
