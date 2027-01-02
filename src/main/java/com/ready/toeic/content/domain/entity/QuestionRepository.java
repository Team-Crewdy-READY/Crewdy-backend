package com.ready.toeic.content.domain.entity;

import com.ready.toeic.content.domain.ContentStatus;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    @Query("""
            select q.id as id, q.typeId as typeId, q.difficulty as difficulty, q.conceptId as conceptId from Question q
            where q.status = PUBLISHED and q.typeId in :typeIds and (:level is null or q.difficulty = :level)""")
    List<Candidate> findCandidates(Collection<Long> typeIds, Integer level);

    @Query("select q.questionNo from Question q where q.questionNo in :questionNos")
    List<String> findExistingNos(Collection<String> questionNos);

    @Query("select q from Question q left join fetch q.choices where q.id in :ids")
    List<Question> findWithChoices(Collection<Long> ids);

    @Query("""
            select q.id as id, q.status as status, q.part as part, q.typeId as typeId, q.replacedById as replacedById
            from Question q where q.id in :ids""")
    List<Status> findStatuses(Collection<Long> ids);

    interface Candidate {
        long getId();

        long getTypeId();

        int getDifficulty();

        Long getConceptId();
    }

    interface Status {
        long getId();

        ContentStatus getStatus();

        int getPart();

        long getTypeId();

        Long getReplacedById();
    }
}
