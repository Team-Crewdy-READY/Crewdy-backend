package com.ready.toeic.content.domain.entity;

import com.ready.toeic.content.domain.ContentStatus;
import com.ready.toeic.content.domain.PermissionStatus;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface WordRepository extends JpaRepository<Word, Long> {

    /** 뜻과 예문은 순번 1의 것이다 (D02) */
    String ROW = """
            select w.id as id, w.word as word, m.meaning as meaning, m.example as example, m.exampleMeaning as exampleMeaning,
                   w.difficulty as level, w.status as status, w.permissionStatus as permissionStatus
            from Word w join w.meanings m on m.seq = 1
            """;

    @Query("select w.word from Word w where w.word in :words")
    List<String> findExisting(Collection<String> words);

    @Query(ROW + "where (:status is null or w.status = :status) order by w.id desc")
    Slice<Row> findRows(ContentStatus status, Pageable page);

    @Query(ROW + "where w.id = :id")
    Row findRow(long id);

    @Modifying(clearAutomatically = true)
    @Query("update Word w set w.status = HIDDEN where w.id = :id and w.status = PUBLISHED")
    int hide(long id);

    /** 허락받지 않은 것은 다시 공개하지 않는다 (D02) */
    @Modifying(clearAutomatically = true)
    @Query("update Word w set w.status = PUBLISHED where w.id = :id and w.status = HIDDEN and w.permissionStatus = ALLOWED")
    int publish(long id);

    interface Row {
        long getId();

        String getWord();

        String getMeaning();

        String getExample();

        String getExampleMeaning();

        Integer getLevel();

        ContentStatus getStatus();

        PermissionStatus getPermissionStatus();
    }
}
