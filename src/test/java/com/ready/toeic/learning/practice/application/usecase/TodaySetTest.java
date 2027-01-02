package com.ready.toeic.learning.practice.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TodaySetTest {

    @Test
    @DisplayName("[개발규칙 1-1] 풀이용 값에는 아래 칸만 있다. 문제에는 정답, 해설, 해석, 유형, 난이도, 고른 이유, 오답 이유가 없다")
    void 풀이용_값의_칸() {
        // 칸을 더하려면 답을 내기 전에 보여도 되는지 먼저 본다
        assertThat(fields(TodaySet.class))
                .containsExactly("setId", "day", "level", "requestedCount", "pickedBy", "items", "typeReasons");
        assertThat(fields(Allocation.class)).containsExactly("typeId", "count", "reason", "solved", "correct");
        assertThat(fields(TodaySet.Item.class)).containsExactly("itemId", "question", "excluded");
        assertThat(fields(QuestionContent.class)).containsExactly("id", "part", "sentence", "choices");
        assertThat(fields(QuestionContent.Choice.class)).containsExactly("label", "text");
    }

    private static List<String> fields(Class<?> type) {
        return Arrays.stream(type.getRecordComponents()).map(RecordComponent::getName).toList();
    }
}
