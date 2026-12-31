package com.ready.toeic.content.domain.entity;

import com.ready.toeic.content.domain.ImportKind;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 등록에 성공한 파일. (자료 종류, 해시)가 UNIQUE라 같은 파일은 한 번만 등록된다 */
@Entity
public class ImportFile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private ImportKind kind;

    private String fileName;

    @JdbcTypeCode(SqlTypes.CHAR)
    private String contentHash;

    private int rowCount;
    private Long uploadedBy;
    private Instant uploadedAt;

    protected ImportFile() {
    }

    public ImportFile(ImportKind kind, String fileName, String contentHash, int rowCount, long uploadedBy, Instant uploadedAt) {
        this.kind = kind;
        this.fileName = fileName;
        this.contentHash = contentHash;
        this.rowCount = rowCount;
        this.uploadedBy = uploadedBy;
        this.uploadedAt = uploadedAt;
    }

    public Long getId() {
        return id;
    }

    public String getFileName() {
        return fileName;
    }

    public int getRowCount() {
        return rowCount;
    }

    public Instant getUploadedAt() {
        return uploadedAt;
    }
}
