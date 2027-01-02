package com.ready.toeic.learning.practice.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** 세트에 담긴 문제 하나. 유형, 난이도, 개념은 낼 당시의 값이고 문제를 고쳐도 바꾸지 않는다. */
@Entity
public class StudyItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long studySetId;
    private long questionId;
    private int itemOrder;
    private String pickReason;
    private long typeIdAt;
    private int difficultyAt;
    private Long conceptIdAt;

    protected StudyItem() {
    }

    public StudyItem(long studySetId, long questionId, int itemOrder, String pickReason,
            long typeIdAt, int difficultyAt, Long conceptIdAt) {
        this.studySetId = studySetId;
        this.questionId = questionId;
        this.itemOrder = itemOrder;
        this.pickReason = pickReason;
        this.typeIdAt = typeIdAt;
        this.difficultyAt = difficultyAt;
        this.conceptIdAt = conceptIdAt;
    }

    public Long getId() {
        return id;
    }

    public long getQuestionId() {
        return questionId;
    }
}
