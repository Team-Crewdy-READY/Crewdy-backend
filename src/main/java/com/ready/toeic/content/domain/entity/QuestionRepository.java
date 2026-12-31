package com.ready.toeic.content.domain.entity;

import com.ready.toeic.content.domain.ContentStatus;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    @Query("""
            select q.id as id, q.typeId as typeId, q.difficulty as difficulty, q.conceptId as conceptId from Question q
            where q.status = PUBLISHED and q.typeId in :typeIds and (:level is null or q.difficulty = :level)""")
    List<Candidate> findCandidates(Collection<Long> typeIds, Integer level);

    @Query("""
            select q.id as id, q.questionNo as code, q.part as part, t.name as type, q.difficulty as level, q.source as source, q.status as status,
                   q.body as sentence
            from Question q join QuestionType t on t.id = q.typeId
            where (:part is null or q.part = :part) and (:type is null or t.name = :type) and (:status is null or q.status = :status)
            order by q.id""")
    Slice<Row> findRows(Integer part, String type, ContentStatus status, Pageable page);

    /** 공개된 것만 숨긴다. 두 사람이 함께 눌러도 한 번만 바뀐다 (D02) */
    @Modifying(clearAutomatically = true)
    @Query("update Question q set q.status = HIDDEN, q.version = q.version + 1 where q.id = :id and q.status = PUBLISHED")
    int hide(long id);

    /** 고친 문제로 바꿨거나 허락받지 않은 것은 다시 공개하지 않는다 (D02) */
    @Modifying(clearAutomatically = true)
    @Query("""
            update Question q set q.status = PUBLISHED, q.version = q.version + 1
            where q.id = :id and q.status = HIDDEN and q.permissionStatus = ALLOWED and q.replacedById is null""")
    int publish(long id);

    /** 아직 닫지 않은 문제 오류. 없는 문제는 빠진다 */
    @Query(nativeQuery = true, value = """
            SELECT question_id AS questionId, COUNT(*) AS reportCount FROM question_report
            WHERE question_id IN (:questionIds) AND closed_at IS NULL GROUP BY question_id""")
    List<OpenReports> countOpenReports(Collection<Long> questionIds);

    @Query("select q.questionNo from Question q where q.questionNo in :questionNos")
    List<String> findExistingNos(Collection<String> questionNos);

    @Query("select q from Question q left join fetch q.choices where q.id in :ids")
    List<Question> findWithChoices(Collection<Long> ids);

    @Query("""
            select q.id as id, q.status as status, q.part as part, q.typeId as typeId, q.replacedById as replacedById
            from Question q where q.id in :ids""")
    List<Status> findStatuses(Collection<Long> ids);

    interface Row {
        long getId();

        String getCode();

        int getPart();

        String getType();

        int getLevel();

        String getSource();

        ContentStatus getStatus();

        String getSentence();
    }

    interface OpenReports {
        long getQuestionId();

        int getReportCount();
    }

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
