package com.ready.toeic.content.domain.entity;

import com.ready.toeic.content.domain.ContentStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import java.util.ArrayList;
import java.util.List;

@Entity
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private int part;
    private long typeId;

    /** 개념 목록의 표가 나오기 전에는 비어 있다 (docs#172) */
    private Long conceptId;

    private String body;
    private String answer;
    private String explanation;
    private String translation;
    private int difficulty;
    private String source;

    @Enumerated(EnumType.STRING)
    private ContentStatus status;

    private Long replacedById;

    @OneToMany(mappedBy = "question")
    @OrderBy("label")
    private List<QuestionChoice> choices = new ArrayList<>();

    protected Question() {
    }

    public Long getId() {
        return id;
    }

    public int getPart() {
        return part;
    }

    public long getTypeId() {
        return typeId;
    }

    public String getBody() {
        return body;
    }

    public String getAnswer() {
        return answer;
    }

    public String getExplanation() {
        return explanation;
    }

    public String getTranslation() {
        return translation;
    }

    public String getSource() {
        return source;
    }

    public List<QuestionChoice> getChoices() {
        return choices;
    }
}
