package com.ready.toeic.learning.practice.infrastructure.persistence;

import com.ready.toeic.learning.practice.domain.model.LearnerLevel;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "learner_level")
class LearnerLevelEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long accountId;
    private int part;
    private int level;
    private Instant leveledAt;

    protected LearnerLevelEntity() {
    }

    LearnerLevelEntity(LearnerLevel level) {
        this.accountId = level.accountId();
        this.part = level.part();
        this.level = level.level();
        this.leveledAt = level.leveledAt();
    }

    LearnerLevel toModel() {
        return new LearnerLevel(accountId, part, level, leveledAt);
    }
}
