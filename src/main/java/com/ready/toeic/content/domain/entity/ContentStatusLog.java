package com.ready.toeic.content.domain.entity;

import com.ready.toeic.content.domain.HideReason;
import com.ready.toeic.content.domain.StatusAction;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;

/** 콘텐츠 작업 기록. 고치거나 지우지 않는다 (D02) */
@Entity
public class ContentStatusLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 셋 가운데 하나만 채운다 */
    private Long questionId;
    private Long wordId;
    private Long lessonId;

    @Enumerated(EnumType.STRING)
    private StatusAction action;

    @Enumerated(EnumType.STRING)
    private HideReason reasonKind;

    private String reason;

    /** 응답에 넣지 않는다 (D-109) */
    private Long actedBy;

    private Instant actedAt;

    protected ContentStatusLog() {
    }

    /** @param reasonKind 다시 공개할 때는 null */
    public static ContentStatusLog ofQuestion(long questionId, StatusAction action, HideReason reasonKind, String reason, long actedBy, Instant actedAt) {
        ContentStatusLog log = of(action, reason, actedBy, actedAt);
        log.questionId = questionId;
        log.reasonKind = reasonKind;
        return log;
    }

    public static ContentStatusLog ofWord(long wordId, StatusAction action, String reason, long actedBy, Instant actedAt) {
        ContentStatusLog log = of(action, reason, actedBy, actedAt);
        log.wordId = wordId;
        return log;
    }

    public static ContentStatusLog ofLesson(long lessonId, StatusAction action, String reason, long actedBy, Instant actedAt) {
        ContentStatusLog log = of(action, reason, actedBy, actedAt);
        log.lessonId = lessonId;
        return log;
    }

    private static ContentStatusLog of(StatusAction action, String reason, long actedBy, Instant actedAt) {
        ContentStatusLog log = new ContentStatusLog();
        log.action = action;
        log.reason = reason;
        log.actedBy = actedBy;
        log.actedAt = actedAt;
        return log;
    }

    public HideReason getReasonKind() {
        return reasonKind;
    }

    public String getReason() {
        return reason;
    }

    public Instant getActedAt() {
        return actedAt;
    }
}
