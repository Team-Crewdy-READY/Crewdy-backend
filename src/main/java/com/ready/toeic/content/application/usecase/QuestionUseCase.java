package com.ready.toeic.content.application.usecase;

import java.util.Collection;
import java.util.List;

/**
 * 다른 도메인이 문제를 읽는 곳 (docs의 M1_도메인_내부_인터페이스 I02).
 * 번호로 묻는 것은 숨긴 문제도 주고, 없는 번호는 빼며, 결과의 순서를 정하지 않는다.
 */
public interface QuestionUseCase {

    /** 공개된 것만. @param level 비우면 모든 난이도 */
    List<QuestionCandidate> listCandidates(Collection<Long> typeIds, Integer level);

    /** 풀이용. 정답과 해설이 없다 */
    List<QuestionContent> getContents(Collection<Long> questionIds);

    /** 채점용. practice만 부르고, 풀이 전 응답에 넣지 않는다 */
    List<GradingKey> getGradingKeys(Collection<Long> questionIds);

    List<QuestionStatus> getStatuses(Collection<Long> questionIds);

    /** 파트, 유형의 순서대로 */
    List<QuestionTypeInfo> listTypes();

    /** 숨기고 다시 공개한 기록. 오래된 것부터 */
    List<VisibilityChange> listVisibilityHistory(Collection<Long> questionIds);
}
