package com.ready.toeic.content.domain.entity;

import com.ready.toeic.content.domain.ImportKind;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportFileRepository extends JpaRepository<ImportFile, Long> {

    Optional<ImportFile> findByKindAndContentHash(ImportKind kind, String contentHash);
}
