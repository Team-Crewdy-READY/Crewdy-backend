package com.ready.toeic.content.presentation.dto;

import com.ready.toeic.content.application.service.ImportResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

public record ImportResponse(
        @Schema(example = "fake-questions.csv") String fileName,
        @Schema(example = "100") int importedCount,
        @Schema(example = "2027-01-13T10:20:00+09:00") OffsetDateTime importedAt) {

    public static ImportResponse of(ImportResult result) {
        return new ImportResponse(result.fileName(), result.importedCount(),
                result.importedAt().truncatedTo(ChronoUnit.SECONDS).atZone(ZoneId.of("Asia/Seoul")).toOffsetDateTime());
    }
}
