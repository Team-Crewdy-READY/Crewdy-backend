package com.ready.toeic.content.application.service;

import com.ready.toeic.content.application.usecase.GradingKey;
import com.ready.toeic.content.application.usecase.QuestionCandidate;
import com.ready.toeic.content.application.usecase.QuestionContent;
import com.ready.toeic.content.application.usecase.QuestionStatus;
import com.ready.toeic.content.application.usecase.QuestionTypeInfo;
import com.ready.toeic.content.application.usecase.QuestionUseCase;
import com.ready.toeic.content.application.usecase.VisibilityChange;
import com.ready.toeic.content.domain.ChoiceTrap;
import com.ready.toeic.content.domain.ContentStatus;
import com.ready.toeic.content.domain.StatusAction;
import com.ready.toeic.content.domain.entity.ContentStatusLogRepository;
import com.ready.toeic.content.domain.entity.QuestionRepository;
import com.ready.toeic.content.domain.entity.QuestionTypeRepository;
import com.ready.toeic.content.domain.entity.TypeGroup;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class QuestionQueryService implements QuestionUseCase {

    private final QuestionRepository questions;
    private final QuestionTypeRepository types;
    private final ContentStatusLogRepository logs;

    QuestionQueryService(QuestionRepository questions, QuestionTypeRepository types, ContentStatusLogRepository logs) {
        this.questions = questions;
        this.types = types;
        this.logs = logs;
    }

    @Override
    public List<QuestionCandidate> listCandidates(Collection<Long> typeIds, Integer level) {
        return questions.findCandidates(typeIds, level).stream()
                .map(q -> new QuestionCandidate(q.getId(), q.getTypeId(), q.getDifficulty(), q.getConceptId())).toList();
    }

    @Override
    public List<QuestionContent> getContents(Collection<Long> questionIds) {
        return questions.findWithChoices(questionIds).stream()
                .map(q -> new QuestionContent(q.getId(), q.getPart(), q.getBody(), q.getChoices().stream()
                        .map(c -> new QuestionContent.Choice(c.getLabel(), c.getBody())).toList())).toList();
    }

    @Override
    public List<GradingKey> getGradingKeys(Collection<Long> questionIds) {
        return questions.findWithChoices(questionIds).stream()
                .map(q -> new GradingKey(q.getId(), q.getPart(), q.getTypeId(), q.getAnswer(), q.getExplanation(),
                        q.getTranslation(), q.getSource(), ChoiceTrap.VERSION, q.getChoices().stream()
                        .map(c -> new GradingKey.Choice(c.getLabel(), c.getWrongReason(), c.getChoiceTrap().name(),
                                GradingKey.Cause.valueOf(c.getChoiceTrap().cause().name()))).toList())).toList();
    }

    @Override
    public List<QuestionStatus> getStatuses(Collection<Long> questionIds) {
        return questions.findStatuses(questionIds).stream()
                .map(q -> new QuestionStatus(q.getId(), q.getStatus() == ContentStatus.PUBLISHED, q.getPart(),
                        q.getTypeId(), q.getReplacedById())).toList();
    }

    @Override
    public List<QuestionTypeInfo> listTypes() {
        return types.findAllInOrder().stream()
                .map(t -> new QuestionTypeInfo(t.getId(), t.getPart(), t.getName(), t.getSortOrder(), toGroup(t.getTypeGroup())))
                .toList();
    }

    @Override
    public List<VisibilityChange> listVisibilityHistory(Collection<Long> questionIds) {
        return logs.findVisibility(questionIds).stream()
                .map(l -> new VisibilityChange(l.getQuestionId(), l.getAction() == StatusAction.PUBLISH, l.getActedAt())).toList();
    }

    private static QuestionTypeInfo.Group toGroup(TypeGroup group) {
        return group == null ? null : new QuestionTypeInfo.Group(group.getCode(), group.getName(), group.getSortOrder());
    }
}
