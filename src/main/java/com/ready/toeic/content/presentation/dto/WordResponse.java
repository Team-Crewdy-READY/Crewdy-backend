package com.ready.toeic.content.presentation.dto;

import com.ready.toeic.content.domain.ContentStatus;
import com.ready.toeic.content.domain.PermissionStatus;
import com.ready.toeic.content.domain.entity.WordRepository;
import io.swagger.v3.oas.annotations.media.Schema;

public record WordResponse(
        @Schema(example = "501") long wordId,
        @Schema(example = "postpone") String word,
        @Schema(example = "미루다") String meaning,
        @Schema(example = "They postponed the meeting.", nullable = true) String example,
        @Schema(example = "그들은 회의를 미뤘다.", nullable = true) String exampleMeaning,
        @Schema(example = "2", nullable = true) Integer level,
        ContentStatus status,
        PermissionStatus permissionStatus) {

    public static WordResponse of(WordRepository.Row w) {
        return new WordResponse(w.getId(), w.getWord(), w.getMeaning(), w.getExample(), w.getExampleMeaning(), w.getLevel(), w.getStatus(),
                w.getPermissionStatus());
    }
}
