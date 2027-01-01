package com.ready.toeic.content.application.service;

import com.ready.toeic.content.domain.ContentStatus;
import com.ready.toeic.content.domain.HideReason;
import com.ready.toeic.content.domain.StatusAction;
import com.ready.toeic.content.domain.entity.ContentStatusLog;
import com.ready.toeic.content.domain.entity.ContentStatusLogRepository;
import com.ready.toeic.content.domain.entity.LessonRepository;
import com.ready.toeic.content.domain.entity.Question;
import com.ready.toeic.content.domain.entity.QuestionRepository;
import com.ready.toeic.content.domain.entity.QuestionTypeRepository;
import com.ready.toeic.content.domain.entity.WordRepository;
import com.ready.toeic.global.error.CommonErrorCode;
import com.ready.toeic.global.error.ErrorBody;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.SliceImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 콘텐츠 관리자의 문제·단어·개념 자료 목록과 숨기기, 다시 공개 (API명세서 8장) */
@Service
@Transactional(readOnly = true)
public class ContentAdminService {

    private final QuestionRepository questions;
    private final QuestionTypeRepository types;
    private final WordRepository words;
    private final LessonRepository lessons;
    private final ContentStatusLogRepository logs;
    private final Clock clock;

    ContentAdminService(QuestionRepository questions, QuestionTypeRepository types, WordRepository words, LessonRepository lessons,
            ContentStatusLogRepository logs, Clock clock) {
        this.questions = questions;
        this.types = types;
        this.words = words;
        this.lessons = lessons;
        this.logs = logs;
        this.clock = clock;
    }

    /** 거르는 값은 비울 수 있다 */
    public Slice<QuestionSummary> listQuestions(Integer part, String type, ContentStatus status, int page, int size) {
        PageRequest request = PageRequest.of(page, size);
        if (isTooFar(request)) {
            return new SliceImpl<>(List.of(), request, false);
        }
        Slice<QuestionRepository.Row> rows = questions.findRows(part, type, status, request);
        Map<Long, Integer> reports = countOpenReports(rows.map(QuestionRepository.Row::getId).getContent());
        return rows.map(row -> new QuestionSummary(row, reports.getOrDefault(row.getId(), 0)));
    }

    public QuestionDetail getQuestion(long questionId) {
        Question question = questions.findWithChoices(List.of(questionId)).stream().findFirst()
                .orElseThrow(() -> new ContentException(CommonErrorCode.NOT_FOUND));
        return new QuestionDetail(question,
                types.findById(question.getTypeId()).orElseThrow().getName(),
                question.getStatus() == ContentStatus.HIDDEN
                        ? logs.findFirstByQuestionIdAndActionOrderByIdDesc(questionId, StatusAction.HIDE).orElse(null) : null,
                question.getReplacedById() == null ? null : questions.findById(question.getReplacedById()).orElseThrow().getQuestionNo(),
                countOpenReports(List.of(questionId)).getOrDefault(questionId, 0));
    }

    @Transactional
    public QuestionDetail changeQuestionStatus(long questionId, ContentStatus status, HideReason reasonCode, String reason, long accountId) {
        List<ErrorBody.Field> errors = new ArrayList<>();
        if (status == ContentStatus.HIDDEN && reasonCode == null) {
            errors.add(new ErrorBody.Field("reasonCode", "이유를 골라 주세요."));
        }
        if (status == ContentStatus.PUBLISHED && reasonCode != null) {
            errors.add(new ErrorBody.Field("reasonCode", "다시 공개할 때는 넣지 않아요."));
        }
        check(status, reason, errors);
        int changed = status == ContentStatus.HIDDEN ? questions.hide(questionId) : questions.publish(questionId);
        checkChanged(changed, questions.existsById(questionId));
        logs.save(ContentStatusLog.ofQuestion(questionId, action(status), reasonCode, reason.strip(), accountId, now()));
        return getQuestion(questionId);
    }

    public Slice<WordRepository.Row> listWords(ContentStatus status, int page, int size) {
        PageRequest request = PageRequest.of(page, size);
        return isTooFar(request) ? new SliceImpl<>(List.of(), request, false) : words.findRows(status, request);
    }

    @Transactional
    public WordRepository.Row changeWordStatus(long wordId, ContentStatus status, String reason, long accountId) {
        check(status, reason, new ArrayList<>());
        int changed = status == ContentStatus.HIDDEN ? words.hide(wordId) : words.publish(wordId);
        checkChanged(changed, words.existsById(wordId));
        logs.save(ContentStatusLog.ofWord(wordId, action(status), reason.strip(), accountId, now()));
        return words.findRow(wordId);
    }

    public Slice<LessonRepository.Row> listLessons(ContentStatus status, int page, int size) {
        PageRequest request = PageRequest.of(page, size);
        return isTooFar(request) ? new SliceImpl<>(List.of(), request, false) : lessons.findRows(status, request);
    }

    @Transactional
    public LessonRepository.Row changeLessonStatus(long lessonId, ContentStatus status, String reason, long accountId) {
        check(status, reason, new ArrayList<>());
        int changed = status == ContentStatus.HIDDEN ? lessons.hide(lessonId) : lessons.publish(lessonId);
        checkChanged(changed, lessons.existsById(lessonId));
        logs.save(ContentStatusLog.ofLesson(lessonId, action(status), reason.strip(), accountId, now()));
        return lessons.findRow(lessonId);
    }

    /** JPA가 셀 수 있는 자리를 넘은 쪽. 끝을 지난 쪽이므로 빈 목록이다 (API명세서 1-2) */
    private static boolean isTooFar(PageRequest request) {
        return request.getOffset() > Integer.MAX_VALUE;
    }

    private Map<Long, Integer> countOpenReports(List<Long> questionIds) {
        return questionIds.isEmpty() ? Map.of() : questions.countOpenReports(questionIds).stream()
                .collect(Collectors.toMap(QuestionRepository.OpenReports::getQuestionId, QuestionRepository.OpenReports::getReportCount));
    }

    private static void check(ContentStatus status, String reason, List<ErrorBody.Field> errors) {
        if (status == null) {
            errors.add(new ErrorBody.Field("status", "꼭 필요한 값이에요."));
        }
        if (reason == null || CsvRows.isBlank(reason)) {
            errors.add(new ErrorBody.Field("reason", "꼭 필요한 값이에요."));
        } else if (reason.strip().codePointCount(0, reason.strip().length()) > 200) {
            errors.add(new ErrorBody.Field("reason", "200자까지 쓸 수 있어요."));
        }
        if (!errors.isEmpty()) {
            throw new ContentException(errors);
        }
    }

    private static void checkChanged(int changed, boolean exists) {
        if (changed == 0) {
            throw new ContentException(exists ? ContentErrorCode.INVALID_QUESTION_STATUS : CommonErrorCode.NOT_FOUND);
        }
    }

    private static StatusAction action(ContentStatus status) {
        return status == ContentStatus.HIDDEN ? StatusAction.HIDE : StatusAction.PUBLISH;
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
