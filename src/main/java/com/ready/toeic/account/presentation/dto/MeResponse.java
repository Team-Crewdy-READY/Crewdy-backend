package com.ready.toeic.account.presentation.dto;

import com.ready.toeic.account.application.service.Me;
import com.ready.toeic.account.domain.entity.LearningGoal;
import com.ready.toeic.global.security.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

public record MeResponse(
        @Schema(example = "12") long accountId,
        @Schema(example = "김토익") String name,
        Role role,
        boolean aiConsent,
        @Schema(description = "목표를 한 번도 저장하지 않았거나 관리자면 null", nullable = true) Goal goal,
        @Schema(description = "서버의 오늘 (KST)", example = "2027-01-13") LocalDate today,
        boolean demo) {

    public record Goal(
            @Schema(example = "700", nullable = true) Integer targetScore,
            @Schema(example = "2027-02-28", nullable = true) LocalDate examDate,
            @Schema(description = "null이면 계획이 정한다", example = "20", nullable = true) Integer dailyCount) {
    }

    public static MeResponse of(Me me) {
        LearningGoal goal = me.goal();
        return new MeResponse(me.account().getId(), me.account().getName(), me.account().getRole(), me.account().hasAiConsent(),
                goal == null ? null : new Goal(goal.getTargetScore(), goal.getExamDate(), goal.getDailyCount()),
                me.today(), false);   // shortcut: 시연 계정이 아직 없다. docs#180에서 정한다
    }
}
