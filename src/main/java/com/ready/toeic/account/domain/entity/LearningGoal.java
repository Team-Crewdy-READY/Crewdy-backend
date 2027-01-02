package com.ready.toeic.account.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/** 계정마다 하나. 칸은 모두 비어 있을 수 있다 */
@Entity
public class LearningGoal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long accountId;
    private Integer targetScore;
    private LocalDate examDate;
    private Integer dailyCount;

    /** 값이 실제로 바뀐 때. 계획과 AI 분석이 목표가 바뀌었는지를 이것으로 안다 (I01, I14) */
    private Instant updatedAt;

    protected LearningGoal() {
    }

    public LearningGoal(long accountId, Instant now) {
        this.accountId = accountId;
        this.updatedAt = now;
    }

    public void change(Integer targetScore, LocalDate examDate, Integer dailyCount, Instant now) {
        if (Objects.equals(this.targetScore, targetScore) && Objects.equals(this.examDate, examDate)
                && Objects.equals(this.dailyCount, dailyCount)) {
            return;
        }
        this.targetScore = targetScore;
        this.examDate = examDate;
        this.dailyCount = dailyCount;
        this.updatedAt = now;
    }

    public Integer getTargetScore() {
        return targetScore;
    }

    public LocalDate getExamDate() {
        return examDate;
    }

    public Integer getDailyCount() {
        return dailyCount;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
