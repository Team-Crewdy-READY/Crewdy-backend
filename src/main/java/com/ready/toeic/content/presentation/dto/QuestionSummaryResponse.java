package com.ready.toeic.content.presentation.dto;

import com.ready.toeic.content.application.service.QuestionSummary;
import com.ready.toeic.content.domain.ContentStatus;
import com.ready.toeic.content.domain.entity.QuestionRepository;
import io.swagger.v3.oas.annotations.media.Schema;

/** 정답과 해설을 넣지 않는다 */
public record QuestionSummaryResponse(
        @Schema(example = "301") long questionId,
        @Schema(example = "FAKE-0301") String code,
        @Schema(example = "5") int part,
        @Schema(example = "전치사") String type,
        @Schema(example = "3") int level,
        @Schema(example = "PARTNER") String source,
        ContentStatus status,
        @Schema(example = "The meeting will be held ------- Friday.", nullable = true) String sentence,
        @Schema(example = "2") int openReportCount) {

    public static QuestionSummaryResponse of(QuestionSummary summary) {
        QuestionRepository.Row q = summary.question();
        return new QuestionSummaryResponse(q.getId(), q.getCode(), q.getPart(), q.getType(), q.getLevel(), q.getSource(), q.getStatus(),
                q.getSentence(), summary.openReportCount());
    }
}
