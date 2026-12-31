package com.ready.toeic.content.presentation.dto;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Slice;

/** 쪽을 나누는 목록 (API명세서 1-2). 전체 개수는 주지 않는다 */
public record PageResponse<T>(List<T> items, int page, boolean hasNext) {

    public static <S, T> PageResponse<T> of(Slice<S> slice, Function<S, T> toItem) {
        return new PageResponse<>(slice.map(toItem).getContent(), slice.getNumber(), slice.hasNext());
    }
}
