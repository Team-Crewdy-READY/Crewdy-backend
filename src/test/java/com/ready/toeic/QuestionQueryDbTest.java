package com.ready.toeic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.ready.toeic.content.application.usecase.GradingKey;
import com.ready.toeic.content.application.usecase.GradingKey.Cause;
import com.ready.toeic.content.application.usecase.QuestionCandidate;
import com.ready.toeic.content.application.usecase.QuestionContent;
import com.ready.toeic.content.application.usecase.QuestionStatus;
import com.ready.toeic.content.application.usecase.QuestionTypeInfo;
import com.ready.toeic.content.application.usecase.QuestionUseCase;
import com.ready.toeic.content.application.usecase.VisibilityChange;
import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** 문제는 모두 지어낸 것이다 (D-010). */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class QuestionQueryDbTest {

    @Autowired
    QuestionUseCase questions;

    @Autowired
    JdbcTemplate jdbc;

    TestRows rows;
    long type;
    long shown;
    long hidden;

    @BeforeEach
    void setUp() {
        rows = new TestRows(jdbc);
        type = rows.type();
        shown = rows.question(type, null);
        hidden = rows.question(type, null);
        jdbc.update("UPDATE question SET status = 'HIDDEN', replaced_by_id = ? WHERE id = ?", shown, hidden);
    }

    @Test
    @DisplayName("[I02] 후보는 공개된 것만 주고, 난이도를 비우면 모든 난이도를 준다")
    void 후보() {
        long easy = rows.question(type, null);
        jdbc.update("UPDATE question SET difficulty = 1, concept_id = NULL WHERE id = ?", easy);
        rows.question(rows.type(), null);

        assertThat(questions.listCandidates(List.of(type), null)).containsExactlyInAnyOrder(
                new QuestionCandidate(shown, type, 3, 7L), new QuestionCandidate(easy, type, 1, null));
        assertThat(questions.listCandidates(List.of(type), 1)).extracting(QuestionCandidate::questionId).containsExactly(easy);
        assertThat(questions.listCandidates(List.of(type), 5)).isEmpty();
    }

    @Test
    @DisplayName("[개발규칙 1-1] 풀이용 값에는 정답, 해설, 해석, 유형, 오답 이유의 칸이 없다")
    void 풀이용() {
        choice(hidden, "B", "가짜 보기 B", "가짜 오답 이유", "UNKNOWN");
        choice(hidden, "A", "가짜 보기 A", null, "UNKNOWN");

        assertThat(questions.getContents(List.of(hidden, Long.MAX_VALUE))).containsExactly(new QuestionContent(hidden, 5, "가짜 문장",
                List.of(new QuestionContent.Choice("A", "가짜 보기 A"), new QuestionContent.Choice("B", "가짜 보기 B"))));
        assertThat(Stream.of(QuestionContent.class, QuestionContent.Choice.class).flatMap(r -> Stream.of(r.getRecordComponents()))
                .map(RecordComponent::getName)).containsExactly("questionId", "part", "sentence", "choices", "label", "text");
    }

    @Test
    @DisplayName("[docs#174] 채점용 값은 숨긴 문제도 주고, 보기마다 함정 코드와 틀린 원인을 준다")
    void 채점용() {
        choice(hidden, "A", "가짜 보기 A", null, "UNKNOWN");
        choice(hidden, "B", "가짜 보기 B", "가짜 이유 B", "POS_ADV_ADJ");
        choice(hidden, "C", "가짜 보기 C", "가짜 이유 C", "LEX_SIMILAR");
        choice(hidden, "D", "가짜 보기 D", "가짜 이유 D", "LEX_CONTEXT");
        jdbc.update("UPDATE question SET translation = '가짜 해석' WHERE id = ?", hidden);

        assertThat(questions.getGradingKeys(List.of(hidden))).containsExactly(new GradingKey(hidden, 5, type, "A", "가짜 해설", "가짜 해석",
                "PARTNER", "trap-1", List.of(
                        new GradingKey.Choice("A", null, "UNKNOWN", Cause.UNKNOWN),
                        new GradingKey.Choice("B", "가짜 이유 B", "POS_ADV_ADJ", Cause.GRAMMAR),
                        new GradingKey.Choice("C", "가짜 이유 C", "LEX_SIMILAR", Cause.TRAP),
                        new GradingKey.Choice("D", "가짜 이유 D", "LEX_CONTEXT", Cause.VOCA))));
    }

    @Test
    @DisplayName("[I02] 상태는 숨긴 것도 주고 이어진 새 문제를 알린다. 없는 번호는 뺀다")
    void 상태() {
        assertThat(questions.getStatuses(List.of(shown, hidden, Long.MAX_VALUE))).containsExactlyInAnyOrder(
                new QuestionStatus(shown, true, 5, type, null), new QuestionStatus(hidden, false, 5, type, shown));
    }

    @Test
    @DisplayName("[docs#172] 빈 DB에 Part 5의 유형 8개와 묶음 4개가 순서대로 있다")
    void 유형() {
        assertThat(questions.listTypes()).filteredOn(t -> t.group() != null)
                .extracting(QuestionTypeInfo::part, QuestionTypeInfo::name, QuestionTypeInfo::sortOrder, t -> t.group().code(), t -> t.group().name(),
                        t -> t.group().sortOrder())
                .containsExactly(
                        tuple(5, "품사", 1, "TG01", "품사·문장 구조", 1), tuple(5, "문장 구조", 2, "TG01", "품사·문장 구조", 1),
                        tuple(5, "시제", 3, "TG02", "동사·준동사", 2), tuple(5, "준동사", 4, "TG02", "동사·준동사", 2),
                        tuple(5, "전치사", 5, "TG03", "전치사·접속사", 3), tuple(5, "접속사", 6, "TG03", "전치사·접속사", 3),
                        tuple(5, "문맥 어휘", 7, "TG04", "어휘·표현", 4), tuple(5, "관용 표현", 8, "TG04", "어휘·표현", 4));
        assertThat(questions.listTypes()).as("묶음이 없는 유형도 준다").extracting(QuestionTypeInfo::typeId).contains(type);
    }

    @Test
    @DisplayName("[D02] 유형은 번호가 아니라 정한 순서대로 준다")
    void 유형_순서() {
        long first = rows.insert("question_type", "part", 5, "name", TestRows.unique(), "sort_order", 0);

        assertThat(questions.listTypes()).extracting(QuestionTypeInfo::typeId).containsSubsequence(first, type);
    }

    @Test
    @DisplayName("[D02] 숨김 이력은 오래된 것부터 문제, 공개 여부, 시각만 준다")
    void 숨김_이력() {
        LocalDateTime at = TestRows.AT;
        log("PUBLISH", at.plusHours(1));
        log("HIDE", at);
        log("REPLACE", at.plusHours(2));

        Instant first = Instant.parse("2027-01-13T00:00:00Z");
        assertThat(questions.listVisibilityHistory(List.of(hidden, shown))).containsExactly(
                new VisibilityChange(hidden, false, first), new VisibilityChange(hidden, true, first.plusSeconds(3600)));
    }

    @Test
    @DisplayName("[I02] 빈 목록을 물으면 빈 목록을 준다")
    void 빈_목록() {
        assertThat(questions.listCandidates(List.of(), null)).isEmpty();
        assertThat(questions.getContents(List.of())).isEmpty();
        assertThat(questions.getGradingKeys(List.of())).isEmpty();
        assertThat(questions.getStatuses(List.of())).isEmpty();
        assertThat(questions.listVisibilityHistory(List.of())).isEmpty();
    }

    private void choice(long question, String label, String body, String wrongReason, String trap) {
        rows.insert("question_choice", "question_id", question, "label", label, "body", body, "wrong_reason", wrongReason,
                "choice_trap", trap);
    }

    private void log(String action, LocalDateTime at) {
        rows.insert("content_status_log", "question_id", hidden, "action", action, "reason", "가짜 이유", "acted_at", at);
    }
}
