package com.ready.toeic.content.domain.entity;

import com.ready.toeic.content.domain.ContentStatus;
import com.ready.toeic.content.domain.PermissionStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface LessonRepository extends JpaRepository<Lesson, Long> {

    String ROW = """
            select l.id as id, l.part as part, t.name as type, l.title as title, l.body as body, l.status as status,
                   l.permissionStatus as permissionStatus
            from Lesson l join QuestionType t on t.id = l.typeId
            """;

    List<Lesson> findByTypeIdInAndTitleIn(Collection<Long> typeIds, Collection<String> titles);

    List<Lesson> findByTypeIdInAndStatusOrderById(Collection<Long> typeIds, ContentStatus status);

    Optional<Lesson> findByIdAndStatus(long id, ContentStatus status);

    @Query(ROW + "where (:status is null or l.status = :status) order by l.id desc")
    Slice<Row> findRows(ContentStatus status, Pageable page);

    @Query(ROW + "where l.id = :id")
    Row findRow(long id);

    @Modifying(clearAutomatically = true)
    @Query("update Lesson l set l.status = HIDDEN where l.id = :id and l.status = PUBLISHED")
    int hide(long id);

    /** 허락받지 않은 것은 다시 공개하지 않는다 (D02) */
    @Modifying(clearAutomatically = true)
    @Query("update Lesson l set l.status = PUBLISHED where l.id = :id and l.status = HIDDEN and l.permissionStatus = ALLOWED")
    int publish(long id);

    interface Row {
        long getId();

        int getPart();

        String getType();

        String getTitle();

        String getBody();

        ContentStatus getStatus();

        PermissionStatus getPermissionStatus();
    }
}
