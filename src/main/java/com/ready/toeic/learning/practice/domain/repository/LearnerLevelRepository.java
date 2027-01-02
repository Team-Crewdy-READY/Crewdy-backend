package com.ready.toeic.learning.practice.domain.repository;

import com.ready.toeic.learning.practice.domain.model.LearnerLevel;
import java.util.Optional;

public interface LearnerLevelRepository {

    Optional<LearnerLevel> find(long accountId, int part);

    void add(LearnerLevel level);
}
