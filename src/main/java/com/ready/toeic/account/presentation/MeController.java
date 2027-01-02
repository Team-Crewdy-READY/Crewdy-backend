package com.ready.toeic.account.presentation;

import com.ready.toeic.account.application.service.MeService;
import com.ready.toeic.account.presentation.dto.AiConsentRequest;
import com.ready.toeic.account.presentation.dto.GoalRequest;
import com.ready.toeic.account.presentation.dto.MeResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "내 정보")
@ApiResponse(responseCode = "200", description = "지금 값")
@ApiResponse(responseCode = "401", description = "UNAUTHENTICATED", content = {})
@RestController
@RequestMapping("/api/me")
class MeController {

    private final MeService mes;

    MeController(MeService mes) {
        this.mes = mes;
    }

    @Operation(summary = "내 정보")
    @GetMapping
    MeResponse me(@AuthenticationPrincipal Long accountId) {
        return MeResponse.of(mes.get(accountId));
    }

    @Operation(summary = "목표 저장", description = "바꾼 칸만 보낸다. 보내지 않은 칸은 그대로 두고 null이면 비운다")
    @ApiResponse(responseCode = "400", description = "INVALID_INPUT", content = {})
    @ApiResponse(responseCode = "403", description = "FORBIDDEN, CSRF_INVALID", content = {})
    @PutMapping("/goal")
    MeResponse saveGoal(@AuthenticationPrincipal Long accountId, @RequestBody GoalRequest body) {
        return MeResponse.of(mes.saveGoal(accountId, body.targetScore, body.examDate, body.dailyCount));
    }

    @Operation(summary = "AI 분석 동의 켜기, 끄기", description = "켤 때는 읽은 글의 버전을 함께 보낸다")
    @ApiResponse(responseCode = "400", description = "INVALID_INPUT", content = {})
    @ApiResponse(responseCode = "403", description = "FORBIDDEN, CSRF_INVALID", content = {})
    @PutMapping("/ai-consent")
    MeResponse saveAiConsent(@AuthenticationPrincipal Long accountId, @Valid @RequestBody AiConsentRequest body) {
        return MeResponse.of(mes.saveAiConsent(accountId, body.aiConsent(), body.consentVersion()));
    }
}
