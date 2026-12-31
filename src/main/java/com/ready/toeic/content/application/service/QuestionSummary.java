package com.ready.toeic.content.application.service;

import com.ready.toeic.content.domain.entity.QuestionRepository;

/** 문제 목록의 한 줄. 정답과 해설이 없다 */
public record QuestionSummary(QuestionRepository.Row question, int openReportCount) {
}
