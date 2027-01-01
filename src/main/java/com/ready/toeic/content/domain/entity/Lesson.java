package com.ready.toeic.content.domain.entity;

import com.ready.toeic.content.domain.ContentStatus;
import com.ready.toeic.content.domain.PermissionStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** 유형을 설명하는 개념 자료 */
@Entity
public class Lesson {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private int part;
    private long typeId;
    private String title;
    private String body;
    private String provider;

    @Enumerated(EnumType.STRING)
    private PermissionStatus permissionStatus;

    @Enumerated(EnumType.STRING)
    private ContentStatus status;

    private Long importFileId;

    protected Lesson() {
    }

    /** 협력 학원의 파일로 올린 자료. 허락받은 것만 올리고 바로 공개한다 (D-041, D-052) */
    public static Lesson imported(long importFileId, int part, long typeId, String title, String body, String provider) {
        Lesson lesson = new Lesson();
        lesson.importFileId = importFileId;
        lesson.part = part;
        lesson.typeId = typeId;
        lesson.title = title;
        lesson.body = body;
        lesson.provider = provider;
        lesson.permissionStatus = PermissionStatus.ALLOWED;
        lesson.status = ContentStatus.PUBLISHED;
        return lesson;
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

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }
}
