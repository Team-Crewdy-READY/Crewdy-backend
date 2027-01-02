package com.ready.toeic.account.domain.entity;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LearningGoalRepository extends JpaRepository<LearningGoal, Long> {

    Optional<LearningGoal> findByAccountId(long accountId);
}
