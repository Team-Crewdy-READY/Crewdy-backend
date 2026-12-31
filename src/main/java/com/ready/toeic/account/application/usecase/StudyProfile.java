package com.ready.toeic.account.application.usecase;

import java.time.Instant;
import java.time.LocalDate;

/**
 * 계획과 추천이 쓰는 값 (I01). 목표를 정한 적이 없으면 목표의 칸과 goalChangedAt이 null이다.
 *
 * @param dailyCount    직접 고른 10, 20, 30. null이면 계획이 정한다
 * @param goalChangedAt 목표의 값이 실제로 바뀐 때
 * @param aiConsentedAt null이면 AI 분석에 동의하지 않은 것이다
 */
public record StudyProfile(Integer targetScore, LocalDate examDate, Integer dailyCount, Instant joinedAt,
        Instant goalChangedAt, Instant aiConsentedAt) {
}
