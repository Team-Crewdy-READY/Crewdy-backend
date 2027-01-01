package com.ready.toeic.content.presentation;

import com.ready.toeic.content.application.service.ImportService;
import com.ready.toeic.content.presentation.dto.ImportResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.util.Objects;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "콘텐츠 관리자: 파일 등록")
@ApiResponse(responseCode = "200", description = "등록함. 바로 공개된다")
@ApiResponse(responseCode = "400", description = "INVALID_INPUT", content = {})
@ApiResponse(responseCode = "401", description = "UNAUTHENTICATED", content = {})
@ApiResponse(responseCode = "403", description = "FORBIDDEN", content = {})
@ApiResponse(responseCode = "413", description = "FILE_TOO_LARGE", content = {})
@RestController
class ContentImportController {

    private final ImportService imports;

    ContentImportController(ImportService imports) {
        this.imports = imports;
    }

    @Operation(summary = "문제 파일 등록", description = "UTF-8 CSV 하나. 5MB, 1,000줄까지. 한 줄이라도 틀리면 하나도 저장하지 않고 틀린 줄을 모두 알린다. "
            + "같은 파일을 다시 올리면 처음 결과를 준다")
    @PostMapping(path = "/api/admin/questions/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ImportResponse importQuestions(@AuthenticationPrincipal Long accountId, @RequestPart MultipartFile file) throws IOException {
        return ImportResponse.of(imports.importQuestions(Objects.requireNonNullElse(file.getOriginalFilename(), ""), file.getBytes(), accountId));
    }

    @Operation(summary = "어휘 파일 등록", description = "UTF-8 CSV 하나. 5MB, 1,000줄까지. 한 줄이라도 틀리면 하나도 저장하지 않고 틀린 줄을 모두 알린다. "
            + "같은 파일을 다시 올리면 처음 결과를 준다")
    @PostMapping(path = "/api/admin/words/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ImportResponse importWords(@AuthenticationPrincipal Long accountId, @RequestPart MultipartFile file) throws IOException {
        return ImportResponse.of(imports.importWords(Objects.requireNonNullElse(file.getOriginalFilename(), ""), file.getBytes(), accountId));
    }

    @Operation(summary = "개념 자료 파일 등록", description = "UTF-8 CSV 하나. 5MB, 1,000줄까지. 한 줄이라도 틀리면 하나도 저장하지 않고 틀린 줄을 모두 알린다. "
            + "같은 파일을 다시 올리면 처음 결과를 준다")
    @PostMapping(path = "/api/admin/lessons/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ImportResponse importLessons(@AuthenticationPrincipal Long accountId, @RequestPart MultipartFile file) throws IOException {
        return ImportResponse.of(imports.importLessons(Objects.requireNonNullElse(file.getOriginalFilename(), ""), file.getBytes(), accountId));
    }
}
