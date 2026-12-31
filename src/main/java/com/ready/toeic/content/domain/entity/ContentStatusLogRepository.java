package com.ready.toeic.content.domain.entity;

import com.ready.toeic.content.domain.StatusAction;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ContentStatusLogRepository extends JpaRepository<ContentStatusLog, Long> {

    /** 허락 상태를 고친 기록처럼 공개 여부가 바뀌지 않은 것은 뺀다 */
    @Query("""
            select l.questionId as questionId, l.action as action, l.actedAt as actedAt from ContentStatusLog l
            where l.questionId in :questionIds and l.action in (HIDE, PUBLISH) order by l.actedAt, l.id""")
    List<Visibility> findVisibility(Collection<Long> questionIds);

    Optional<ContentStatusLog> findFirstByQuestionIdAndActionOrderByIdDesc(long questionId, StatusAction action);

    interface Visibility {
        long getQuestionId();

        StatusAction getAction();

        Instant getActedAt();
    }
}
