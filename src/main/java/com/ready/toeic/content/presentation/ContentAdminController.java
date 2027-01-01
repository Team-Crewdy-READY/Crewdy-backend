package com.ready.toeic.content.presentation;

import com.ready.toeic.content.application.service.ContentAdminService;
import com.ready.toeic.content.domain.ContentStatus;
import com.ready.toeic.content.presentation.dto.LessonResponse;
import com.ready.toeic.content.presentation.dto.PageResponse;
import com.ready.toeic.content.presentation.dto.QuestionDetailResponse;
import com.ready.toeic.content.presentation.dto.QuestionStatusRequest;
import com.ready.toeic.content.presentation.dto.QuestionSummaryResponse;
import com.ready.toeic.content.presentation.dto.StatusRequest;
import com.ready.toeic.content.presentation.dto.WordResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "콘텐츠 관리자: 문제, 어휘, 개념 자료")
@ApiResponse(responseCode = "200", description = "OK")
@ApiResponse(responseCode = "400", description = "INVALID_INPUT", content = {})
@ApiResponse(responseCode = "401", description = "UNAUTHENTICATED", content = {})
@ApiResponse(responseCode = "403", description = "FORBIDDEN", content = {})
@RestController
class ContentAdminController {

    private final ContentAdminService content;

    ContentAdminController(ContentAdminService content) {
        this.content = content;
    }

    @Operation(summary = "문제 목록", description = "번호가 작은 것부터. 거르는 값은 모두 넣지 않아도 된다. 정답과 해설은 없다")
    @GetMapping("/api/admin/questions")
    PageResponse<QuestionSummaryResponse> listQuestions(@RequestParam(required = false) Integer part, @RequestParam(required = false) String type,
            @RequestParam(required = false) ContentStatus status, @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return PageResponse.of(content.listQuestions(part, type, status, page, size), QuestionSummaryResponse::of);
    }

    @Operation(summary = "문제 하나와 정답, 해설")
    @ApiResponse(responseCode = "404", description = "NOT_FOUND", content = {})
    @GetMapping("/api/admin/questions/{questionId}")
    QuestionDetailResponse getQuestion(@PathVariable long questionId) {
        return QuestionDetailResponse.of(content.getQuestion(questionId));
    }

    @Operation(summary = "문제 숨기기, 다시 공개", description = "이미 그 상태이거나, 고친 문제로 바꿨거나 허락 상태가 허용이 아닌 것을 다시 공개하면 409")
    @ApiResponse(responseCode = "404", description = "NOT_FOUND", content = {})
    @ApiResponse(responseCode = "409", description = "INVALID_QUESTION_STATUS", content = {})
    @PatchMapping("/api/admin/questions/{questionId}")
    QuestionDetailResponse changeQuestionStatus(@AuthenticationPrincipal Long accountId, @PathVariable long questionId,
            @RequestBody QuestionStatusRequest request) {
        return QuestionDetailResponse.of(content.changeQuestionStatus(questionId, request.status(), request.reasonCode(), request.reason(), accountId));
    }

    @Operation(summary = "어휘 목록", description = "최근에 등록한 것부터")
    @GetMapping("/api/admin/words")
    PageResponse<WordResponse> listWords(@RequestParam(required = false) ContentStatus status, @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return PageResponse.of(content.listWords(status, page, size), WordResponse::of);
    }

    @Operation(summary = "어휘 숨기기, 다시 공개", description = "이미 그 상태이거나, 허락 상태가 허용이 아닌 것을 다시 공개하면 409")
    @ApiResponse(responseCode = "404", description = "NOT_FOUND", content = {})
    @ApiResponse(responseCode = "409", description = "INVALID_QUESTION_STATUS", content = {})
    @PatchMapping("/api/admin/words/{wordId}")
    WordResponse changeWordStatus(@AuthenticationPrincipal Long accountId, @PathVariable long wordId, @RequestBody StatusRequest request) {
        return WordResponse.of(content.changeWordStatus(wordId, request.status(), request.reason(), accountId));
    }

    @Operation(summary = "개념 자료 목록", description = "최근에 등록한 것부터")
    @GetMapping("/api/admin/lessons")
    PageResponse<LessonResponse> listLessons(@RequestParam(required = false) ContentStatus status, @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return PageResponse.of(content.listLessons(status, page, size), LessonResponse::of);
    }

    @Operation(summary = "개념 자료 숨기기, 다시 공개", description = "이미 그 상태이거나, 허락 상태가 허용이 아닌 것을 다시 공개하면 409")
    @ApiResponse(responseCode = "404", description = "NOT_FOUND", content = {})
    @ApiResponse(responseCode = "409", description = "INVALID_QUESTION_STATUS", content = {})
    @PatchMapping("/api/admin/lessons/{lessonId}")
    LessonResponse changeLessonStatus(@AuthenticationPrincipal Long accountId, @PathVariable long lessonId, @RequestBody StatusRequest request) {
        return LessonResponse.of(content.changeLessonStatus(lessonId, request.status(), request.reason(), accountId));
    }
}
