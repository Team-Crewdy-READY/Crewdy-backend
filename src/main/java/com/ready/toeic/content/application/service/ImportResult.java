package com.ready.toeic.content.application.service;

import com.ready.toeic.content.domain.entity.ImportFile;
import java.time.Instant;

public record ImportResult(String fileName, int importedCount, Instant importedAt) {

    static ImportResult of(ImportFile file) {
        return new ImportResult(file.getFileName(), file.getRowCount(), file.getUploadedAt());
    }
}
