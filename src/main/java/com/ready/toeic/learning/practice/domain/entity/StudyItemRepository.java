package com.ready.toeic.learning.practice.domain.entity;

import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface StudyItemRepository extends JpaRepository<StudyItem, Long> {

    List<StudyItem> findByStudySetIdOrderByItemOrder(long studySetId);

    @Query(nativeQuery = true, value = """
            SELECT a.study_item_id FROM answer a JOIN study_item i ON i.id = a.study_item_id WHERE i.study_set_id = :studySetId""")
    Set<Long> findAnsweredItemIds(long studySetId);
}
