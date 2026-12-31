package com.ready.toeic.learning.practice.infrastructure.persistence;

import com.ready.toeic.learning.practice.domain.model.LearnerLevel;
import com.ready.toeic.learning.practice.domain.repository.LearnerLevelRepository;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
class JpaLearnerLevelRepository implements LearnerLevelRepository {

    private final LearnerLevelJpaRepository jpa;

    JpaLearnerLevelRepository(LearnerLevelJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<LearnerLevel> find(long accountId, int part) {
        return jpa.findByAccountIdAndPart(accountId, part).map(LearnerLevelEntity::toModel);
    }

    @Override
    public void add(LearnerLevel level) {
        jpa.save(new LearnerLevelEntity(level));
    }
}
