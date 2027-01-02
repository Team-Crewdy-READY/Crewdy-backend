package com.ready.toeic.account.application.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** 동의의 글과 버전 (API명세서 2장). 화면에 보일 순서다 */
public record Consent(@Schema(description = "가입하거나 AI 분석을 켤 때 그대로 보낸다", example = "2026-12-v1") String version, List<Item> items) {

    public record Item(
            @Schema(allowableValues = {"PRIVACY", "AGE_18", "AI_ANALYSIS"}) String code,
            @Schema(description = "false면 동의하지 않아도 가입한다") boolean required,
            String label,
            @Schema(nullable = true) String description,
            @Schema(description = "[자세히]에 보일 글", nullable = true) List<Block> detail) {
    }

    /** kind가 TEXT면 text, LIST면 items, TABLE이면 headers와 rows만 있다 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Block(@Schema(allowableValues = {"TEXT", "LIST", "TABLE"}) String kind, String text, List<Line> items, List<String> headers, List<List<String>> rows) {
    }

    public record Line(String text, List<String> items) {
    }
}
