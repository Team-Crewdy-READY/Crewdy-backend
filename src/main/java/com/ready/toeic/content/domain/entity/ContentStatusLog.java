package com.ready.toeic.content.domain.entity;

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

    private Long questionId;

    @Enumerated(EnumType.STRING)
    private StatusAction action;

    private Instant actedAt;

    protected ContentStatusLog() {
    }
}
