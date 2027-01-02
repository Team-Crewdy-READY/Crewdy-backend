package com.ready.toeic.content.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/** 유형 묶음. 마이그레이션으로만 넣는다 */
@Entity
public class TypeGroup {

    @Id
    private Long id;

    private String code;
    private String name;
    private int sortOrder;

    protected TypeGroup() {
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public int getSortOrder() {
        return sortOrder;
    }
}
