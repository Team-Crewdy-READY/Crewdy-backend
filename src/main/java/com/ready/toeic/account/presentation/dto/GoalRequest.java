package com.ready.toeic.account.presentation.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.OptBoolean;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.Optional;

/**
 * 바꾼 칸만 보낸다. 보내지 않은 칸은 null, null을 보낸 칸은 빈 Optional이 된다.
 * record로 만들면 보내지 않은 칸도 빈 Optional이 되어 저장된 값이 지워진다.
 */
public class GoalRequest {

    @Schema(description = "10~990 사이의 5의 배수. null이면 비운다", example = "700")
    public Optional<Integer> targetScore;

    @Schema(description = "오늘이나 그 뒤의 날짜. null이면 비운다", example = "2027-02-28")
    @JsonFormat(lenient = OptBoolean.FALSE)   // 빈 글자를 null로 읽지 않는다
    public Optional<LocalDate> examDate;

    @Schema(description = "10, 20, 30. null이면 계획이 정한다", example = "20")
    public Optional<Integer> dailyCount;
}
