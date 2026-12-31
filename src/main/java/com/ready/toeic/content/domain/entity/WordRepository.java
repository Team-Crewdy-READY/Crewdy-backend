package com.ready.toeic.content.domain.entity;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface WordRepository extends JpaRepository<Word, Long> {

    @Query("select w.word from Word w where w.word in :words")
    List<String> findExisting(Collection<String> words);
}
