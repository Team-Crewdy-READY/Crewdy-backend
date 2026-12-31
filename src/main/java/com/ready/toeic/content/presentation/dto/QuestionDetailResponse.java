package com.ready.toeic.content.presentation.dto;

import com.ready.toeic.content.application.service.QuestionDetail;
import com.ready.toeic.content.domain.ContentStatus;
import com.ready.toeic.content.domain.HideReason;
import com.ready.toeic.content.domain.PermissionStatus;
import com.ready.toeic.content.domain.entity.ContentStatusLog;
import com.ready.toeic.content.domain.entity.Question;
import com.ready.toeic.content.domain.entity.QuestionChoice;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

public record QuestionDetailResponse(
        @Schema(example = "301") long questionId,
        @Schema(example = "FAKE-0301") String code,
        @Schema(example = "5") int part,
        @Schema(example = "전치사") String type,
        @Schema(example = "3") int level,
        @Schema(example = "PARTNER") String source,
        ContentStatus status,
        @Schema(example = "The meeting will be held ------- Friday.", nullable = true) String sentence,
        @Schema(example = "{\"A\": \"on\", \"B\": \"in\", \"C\": \"at\", \"D\": \"of\"}") Map<String, String> choices,
        @Schema(example = "A") String answer,
        @Schema(example = "요일 앞에는 on을 쓴다.") String explanation,
        @Schema(description = "정답 보기는 없다", example = "{\"B\": \"in은 월이나 연도 앞에 쓴다.\"}") Map<String, String> choiceReasons,
        @Schema(example = "회의는 금요일에 열린다.", nullable = true) String translation,
        @Schema(example = "가짜 제공처") String provider,
        PermissionStatus permissionStatus,
        @Schema(description = "공개된 문제면 null", nullable = true) Hidden hidden,
        @Schema(example = "FAKE-0412", nullable = true) String replacementCode,
        @Schema(description = "푼 사람의 수. 학습과 이어지기 전에는 null", nullable = true) Integer solvedCount,
        @Schema(example = "2") int openReportCount,
        @Schema(example = "3") int version) {

    public record Hidden(
            HideReason reasonCode,
            @Schema(example = "보기 두 개가 정답이 됨") String reason,
            @Schema(example = "2027-01-13T10:00:00+09:00") OffsetDateTime at) {
    }

    public static QuestionDetailResponse of(QuestionDetail detail) {
        Question q = detail.question();
        Map<String, String> choices = new LinkedHashMap<>();
        Map<String, String> reasons = new LinkedHashMap<>();
        for (QuestionChoice choice : q.getChoices()) {
            choices.put(choice.getLabel(), choice.getBody());
            if (choice.getWrongReason() != null) {
                reasons.put(choice.getLabel(), choice.getWrongReason());
            }
        }
        ContentStatusLog hidden = detail.hidden();
        return new QuestionDetailResponse(q.getId(), q.getQuestionNo(), q.getPart(), detail.type(), q.getDifficulty(), q.getSource(), q.getStatus(),
                q.getBody(), choices, q.getAnswer(), q.getExplanation(), reasons, q.getTranslation(), q.getProvider(), q.getPermissionStatus(),
                hidden == null ? null : new Hidden(hidden.getReasonKind(), hidden.getReason(),
                        hidden.getActedAt().truncatedTo(ChronoUnit.SECONDS).atZone(ZoneId.of("Asia/Seoul")).toOffsetDateTime()),
                detail.replacementCode(), null, detail.openReportCount(), q.getVersion());
    }
}
