package com.ready.toeic.learning.practice.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface LearnerLevelJpaRepository extends JpaRepository<LearnerLevelEntity, Long> {

    Optional<LearnerLevelEntity> findByAccountIdAndPart(long accountId, int part);
}
