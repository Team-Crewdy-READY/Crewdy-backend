package com.ready.toeic.content.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.ready.toeic.content.domain.ChoiceTrap.Cause;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ChoiceTrapTest {

    @Test
    @DisplayName("[D02] 어휘는 둘, 함정은 하나이고 나머지는 모두 문법이다")
    void 틀린_원인() {
        assertThat(ChoiceTrap.values()).hasSize(22);
        assertThat(of(Cause.VOCA)).containsExactly(ChoiceTrap.LEX_COLLOCATION, ChoiceTrap.LEX_CONTEXT);
        assertThat(of(Cause.TRAP)).containsExactly(ChoiceTrap.LEX_SIMILAR);
        assertThat(of(Cause.UNKNOWN)).containsExactly(ChoiceTrap.UNKNOWN);
    }

    private static ChoiceTrap[] of(Cause cause) {
        return Arrays.stream(ChoiceTrap.values()).filter(trap -> trap.cause() == cause).toArray(ChoiceTrap[]::new);
    }
}
