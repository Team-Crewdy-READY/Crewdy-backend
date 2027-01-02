package com.ready.toeic.content.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

/** 문제 유형. 마이그레이션으로만 넣는다 */
@Entity
public class QuestionType {

    @Id
    private Long id;

    private int part;
    private String name;

    @ManyToOne(fetch = FetchType.LAZY)
    private TypeGroup typeGroup;

    private int sortOrder;

    protected QuestionType() {
    }

    public Long getId() {
        return id;
    }

    public int getPart() {
        return part;
    }

    public String getName() {
        return name;
    }

    /** 없을 수 있다 */
    public TypeGroup getTypeGroup() {
        return typeGroup;
    }

    public int getSortOrder() {
        return sortOrder;
    }
}
