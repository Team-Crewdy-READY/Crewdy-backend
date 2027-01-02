package com.ready.toeic;

import com.ready.toeic.learning.practice.application.port.QuestionPort;
import com.ready.toeic.learning.practice.application.usecase.QuestionContent;
import java.util.Collection;
import java.util.List;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;

/** content와 이어지기 전에 쓰는 가짜 (docs#172). 숨김과 이어진 새 문제는 테스트가 넣은 question 표에서 읽는다. */
@TestConfiguration(proxyBeanMethods = false)
class FakeQuestions {

    @Bean
    @Primary
    QuestionPort fakeQuestionPort(JdbcClient jdbc) {
        return new QuestionPort() {
            @Override
            public List<QuestionContent> getContents(Collection<Long> questionIds) {
                // 순서를 믿지 않는지 보려고 뒤집어 준다
                return questionIds.stream().map(id -> new QuestionContent(id, 5, "가짜 문장 " + id,
                        List.of(new QuestionContent.Choice("A", "가짜 보기")))).toList().reversed();
            }

            @Override
            public List<Status> getStatuses(Collection<Long> questionIds) {
                return questionIds.isEmpty() ? List.of()
                        : jdbc.sql("SELECT id, status = 'PUBLISHED' AS published, replaced_by_id FROM question WHERE id IN (:ids)")
                                .param("ids", questionIds)
                                .query((row, n) -> new Status(row.getLong("id"), row.getBoolean("published"),
                                        row.getObject("replaced_by_id", Long.class))).list();
            }
        };
    }
}
