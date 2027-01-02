package com.ready.toeic.learning.practice.domain.entity;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface StudySetRepository extends JpaRepository<StudySet, Long> {

    Optional<StudySet> findByAccountIdAndStudyDateAndSeq(long accountId, LocalDate studyDate, int seq);

    /** 푼 문제, 그날 세트의 문제, 복습이 있는 문제(끝난 것 포함) */
    @Query(nativeQuery = true, value = """
            SELECT question_id FROM answer WHERE account_id = :accountId
            UNION
            SELECT i.question_id FROM study_item i JOIN study_set s ON s.id = i.study_set_id
            WHERE s.account_id = :accountId AND s.study_date = :day
            UNION
            SELECT question_id FROM review WHERE account_id = :accountId""")
    Set<Long> findUsedQuestionIds(long accountId, LocalDate day);

    @Query(nativeQuery = true, value = "SELECT question_id FROM review WHERE account_id = :accountId AND next_review_on IS NOT NULL")
    Set<Long> findOpenReviewQuestionIds(long accountId);
}
