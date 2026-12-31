package com.ready.toeic.account.application.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** 동의의 글과 버전 (API명세서 2장). 화면에 보일 순서다 */
public record Consent(String version, List<Item> items) {

    public record Item(String code, boolean required, String label, String description, List<Block> detail) {
    }

    /** kind가 TEXT면 text, LIST면 items, TABLE이면 headers와 rows만 있다 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Block(String kind, String text, List<Line> items, List<String> headers, List<List<String>> rows) {
    }

    public record Line(String text, List<String> items) {
    }
}
