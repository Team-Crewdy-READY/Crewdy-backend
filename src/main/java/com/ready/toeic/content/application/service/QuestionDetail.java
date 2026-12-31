package com.ready.toeic.content.application.service;

import com.ready.toeic.content.domain.entity.ContentStatusLog;
import com.ready.toeic.content.domain.entity.Question;

/**
 * 콘텐츠 관리자가 보는 문제 하나.
 *
 * @param hidden 지금 숨긴 기록. 공개된 문제면 null
 * @param replacementCode 고친 새 문제의 번호. 없으면 null
 */
public record QuestionDetail(Question question, String type, ContentStatusLog hidden, String replacementCode, int openReportCount) {
}
