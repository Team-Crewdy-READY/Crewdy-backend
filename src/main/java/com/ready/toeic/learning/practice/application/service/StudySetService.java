package com.ready.toeic.learning.practice.application.service;

import com.ready.toeic.learning.practice.application.port.QuestionPort;
import com.ready.toeic.learning.practice.application.usecase.Allocation;
import com.ready.toeic.learning.practice.application.usecase.QuestionContent;
import com.ready.toeic.learning.practice.application.usecase.QuestionPick;
import com.ready.toeic.learning.practice.application.usecase.StudySetUseCase;
import com.ready.toeic.learning.practice.application.usecase.TodaySet;
import com.ready.toeic.learning.practice.domain.InitialLevel;
import com.ready.toeic.learning.practice.domain.entity.StudyItem;
import com.ready.toeic.learning.practice.domain.entity.StudyItemRepository;
import com.ready.toeic.learning.practice.domain.entity.StudySet;
import com.ready.toeic.learning.practice.domain.entity.StudySetRepository;
import com.ready.toeic.learning.practice.domain.model.LearnerLevel;
import com.ready.toeic.learning.practice.domain.repository.LearnerLevelRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class StudySetService implements StudySetUseCase {

    /** 오늘의 학습은 Part 5만 낸다 (D-102) */
    private static final int TODAY_PART = 5;

    private final StudySetRepository sets;
    private final StudyItemRepository items;
    private final LearnerLevelRepository levels;
    private final QuestionPort questions;
    private final Clock clock;

    StudySetService(StudySetRepository sets, StudyItemRepository items, LearnerLevelRepository levels,
            QuestionPort questions, Clock clock) {
        this.sets = sets;
        this.items = items;
        this.levels = levels;
        this.questions = questions;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TodaySet> findToday(long userId, LocalDate day) {
        return sets.findByAccountIdAndStudyDateAndSeq(userId, day, StudySet.TODAY_SEQ)
                .map(set -> toTodaySet(set, levels.find(userId, TODAY_PART).orElseThrow().level(),
                        items.findByStudySetIdOrderByItemOrder(set.getId())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Integer> getLevel(long userId, LocalDate day, int part) {
        return levels.find(userId, part).map(LearnerLevel::level);
    }

    @Override
    public int initialLevel(Integer targetScore) {
        return InitialLevel.of(targetScore);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> findUsedQuestionIds(long userId, LocalDate day) {
        Set<Long> used = new HashSet<>(sets.findUsedQuestionIds(userId, day));
        // 새 문제가 또 고쳐졌으면 그다음 문제도 뺀다. 이미 본 문제는 다시 묻지 않아 서로 이어져 있어도 끝난다
        Set<Long> linked = new HashSet<>();
        Set<Long> next = sets.findOpenReviewQuestionIds(userId);
        while (!next.isEmpty()) {
            next = questions.getStatuses(next).stream().map(QuestionPort.Status::replacedById)
                    .filter(Objects::nonNull).filter(linked::add).collect(Collectors.toSet());
        }
        used.addAll(linked);
        return used;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public TodaySet openToday(long userId, LocalDate day, int part, Integer targetScore, int requestedCount,
            List<QuestionPick> picks, List<Allocation> allocations, String ruleVersion) {
        if (part != TODAY_PART) {
            throw new IllegalArgumentException("오늘의 학습은 Part 5만 낸다: " + part);
        }
        Optional<TodaySet> opened = findToday(userId, day);
        if (opened.isPresent()) {
            return opened.get();
        }
        if (allocations.stream().mapToInt(Allocation::count).sum() != picks.size()) {
            throw new IllegalArgumentException("추천 이유의 문제 수가 담을 문제 수와 다름");
        }
        LearnerLevel level = levels.find(userId, part).orElseGet(() -> {
            LearnerLevel first = new LearnerLevel(userId, part, InitialLevel.of(targetScore), clock.instant());
            levels.add(first);
            return first;
        });
        StudySet set = sets.save(StudySet.today(userId, day, requestedCount, allocations.stream()
                .map(a -> new StudySet.TypeReason(a.typeId(), a.count(), a.reason().name(), a.solved(), a.correct()))
                .toList(), ruleVersion));
        List<StudyItem> saved = new ArrayList<>();
        for (QuestionPick pick : picks) {
            saved.add(new StudyItem(set.getId(), pick.questionId(), saved.size() + 1, pick.reason().name(),
                    pick.typeId(), pick.difficulty(), pick.conceptId()));
        }
        return toTodaySet(set, level.level(), items.saveAll(saved));
    }

    private TodaySet toTodaySet(StudySet set, int level, List<StudyItem> studyItems) {
        List<Long> questionIds = studyItems.stream().map(StudyItem::getQuestionId).toList();
        Set<Long> published = questions.getStatuses(questionIds).stream()
                .filter(QuestionPort.Status::published).map(QuestionPort.Status::questionId).collect(Collectors.toSet());
        Map<Long, QuestionContent> contents = questions.getContents(questionIds).stream()
                .collect(Collectors.toMap(QuestionContent::id, Function.identity()));
        Set<Long> answered = items.findAnsweredItemIds(set.getId());

        List<TodaySet.Item> shown = studyItems.stream()
                .filter(item -> published.contains(item.getQuestionId()) || answered.contains(item.getId()))
                .map(item -> new TodaySet.Item(item.getId(), Objects.requireNonNull(contents.get(item.getQuestionId())),
                        !published.contains(item.getQuestionId())))
                .toList();
        List<Allocation> reasons = set.getPickReason().stream()
                .map(r -> new Allocation(r.typeId(), r.count(), QuestionPick.Reason.valueOf(r.reason()), r.solved(), r.correct()))
                .toList();
        return new TodaySet(set.getId(), set.getStudyDate(), level, set.getRequestedCount(), set.getPickedBy(), shown, reasons);
    }
}
