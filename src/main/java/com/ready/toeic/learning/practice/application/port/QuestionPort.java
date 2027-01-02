package com.ready.toeic.learning.practice.application.port;

import com.ready.toeic.learning.practice.application.usecase.QuestionContent;
import java.util.Collection;
import java.util.List;

/** practice가 content에 바라는 것 (I02). 숨긴 문제도 주고, 결과의 순서는 정해져 있지 않다. */
public interface QuestionPort {

    List<QuestionContent> getContents(Collection<Long> questionIds);

    List<Status> getStatuses(Collection<Long> questionIds);

    /** @param replacedById 고친 새 문제. 없으면 null (D-042) */
    record Status(long questionId, boolean published, Long replacedById) {
    }
}
