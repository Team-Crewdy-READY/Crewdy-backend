package com.ready.toeic.content.domain.entity;

import com.ready.toeic.content.domain.ChoiceTrap;
import com.ready.toeic.content.domain.ContentStatus;
import com.ready.toeic.content.domain.PermissionStatus;
import jakarta.persistence.CascadeType;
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

    private String questionNo;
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
    private String provider;

    @Enumerated(EnumType.STRING)
    private PermissionStatus permissionStatus;

    @Enumerated(EnumType.STRING)
    private ContentStatus status;

    /** 문제가 바뀔 때마다 1씩 는다. 숨기기도 센다 */
    private int version;

    private Long replacedById;
    private Long importFileId;

    @OneToMany(mappedBy = "question", cascade = CascadeType.PERSIST)
    @OrderBy("label")
    private List<QuestionChoice> choices = new ArrayList<>();

    protected Question() {
    }

    /** 협력 학원의 파일로 올린 문제. 허락받은 것만 올리고 바로 공개한다 (D-041, D-052) */
    public static Question imported(long importFileId, String questionNo, int part, long typeId, String body, String answer,
            String explanation, String translation, int difficulty, String provider) {
        Question question = new Question();
        question.importFileId = importFileId;
        question.questionNo = questionNo;
        question.part = part;
        question.typeId = typeId;
        question.body = body;
        question.answer = answer;
        question.explanation = explanation;
        question.translation = translation;
        question.difficulty = difficulty;
        question.source = "PARTNER";
        question.provider = provider;
        question.permissionStatus = PermissionStatus.ALLOWED;
        question.status = ContentStatus.PUBLISHED;
        return question;
    }

    /** @param wrongReason 정답 보기는 null */
    public void addChoice(String label, String body, String wrongReason, ChoiceTrap trap) {
        choices.add(new QuestionChoice(this, label, body, wrongReason, trap));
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

    public String getQuestionNo() {
        return questionNo;
    }

    public int getDifficulty() {
        return difficulty;
    }

    public String getProvider() {
        return provider;
    }

    public PermissionStatus getPermissionStatus() {
        return permissionStatus;
    }

    public ContentStatus getStatus() {
        return status;
    }

    public int getVersion() {
        return version;
    }

    public Long getReplacedById() {
        return replacedById;
    }
}
