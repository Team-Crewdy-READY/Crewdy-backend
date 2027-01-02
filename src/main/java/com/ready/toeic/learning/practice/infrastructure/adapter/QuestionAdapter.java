package com.ready.toeic.learning.practice.infrastructure.adapter;

import com.ready.toeic.learning.practice.application.port.QuestionPort;
import com.ready.toeic.learning.practice.application.usecase.QuestionContent;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

/** shortcut: 문제를 물으면 오류를 낸다. content의 공개 UseCase가 나오면 이어 준다 (docs#172). */
@Component
class QuestionAdapter implements QuestionPort {

    @Override
    public List<QuestionContent> getContents(Collection<Long> questionIds) {
        return emptyOrFail(questionIds);
    }

    @Override
    public List<Status> getStatuses(Collection<Long> questionIds) {
        return emptyOrFail(questionIds);
    }

    private static <T> List<T> emptyOrFail(Collection<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return List.of();
        }
        throw new UnsupportedOperationException("content와 아직 이어지지 않음 (docs#172)");
    }
}
