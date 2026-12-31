package com.ready.toeic.content.domain.entity;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface QuestionTypeRepository extends JpaRepository<QuestionType, Long> {

    @Query("select t from QuestionType t left join fetch t.typeGroup order by t.part, t.sortOrder, t.id")
    List<QuestionType> findAllInOrder();

    List<QuestionType> findByPart(int part);
}
