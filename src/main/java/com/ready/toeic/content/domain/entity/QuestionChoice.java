package com.ready.toeic.content.domain.entity;

import com.ready.toeic.content.domain.ChoiceTrap;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

@Entity
public class QuestionChoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    private Question question;

    private String label;
    private String body;
    private String wrongReason;

    @Enumerated(EnumType.STRING)
    private ChoiceTrap choiceTrap;

    protected QuestionChoice() {
    }

    QuestionChoice(Question question, String label, String body, String wrongReason, ChoiceTrap choiceTrap) {
        this.question = question;
        this.label = label;
        this.body = body;
        this.wrongReason = wrongReason;
        this.choiceTrap = choiceTrap;
    }

    public String getLabel() {
        return label;
    }

    public String getBody() {
        return body;
    }

    /** 정답 보기에는 없다 */
    public String getWrongReason() {
        return wrongReason;
    }

    public ChoiceTrap getChoiceTrap() {
        return choiceTrap;
    }
}
