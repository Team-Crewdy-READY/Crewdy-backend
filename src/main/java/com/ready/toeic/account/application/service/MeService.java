package com.ready.toeic.account.application.service;

import com.ready.toeic.account.application.usecase.StudyProfile;
import com.ready.toeic.account.application.usecase.StudyProfileUseCase;
import com.ready.toeic.account.domain.entity.Account;
import com.ready.toeic.account.domain.entity.AccountRepository;
import com.ready.toeic.account.domain.entity.AiConsentLog;
import com.ready.toeic.account.domain.entity.AiConsentLogRepository;
import com.ready.toeic.account.domain.entity.LearningGoal;
import com.ready.toeic.account.domain.entity.LearningGoalRepository;
import com.ready.toeic.global.SeoulDate;
import com.ready.toeic.global.error.ErrorBody;
import com.ready.toeic.global.security.Role;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 내 정보, 목표, AI 분석 동의 */
@Service
public class MeService implements StudyProfileUseCase {

    private static final Set<Integer> DAILY_COUNTS = Set.of(10, 20, 30);
    private static final int MAX_YEAR = 9999;   // DB의 DATE가 담는 끝

    private final AccountRepository accounts;
    private final LearningGoalRepository goals;
    private final AiConsentLogRepository aiConsentLogs;
    private final ConsentService consents;
    private final Clock clock;

    MeService(AccountRepository accounts, LearningGoalRepository goals, AiConsentLogRepository aiConsentLogs,
            ConsentService consents, Clock clock) {
        this.accounts = accounts;
        this.goals = goals;
        this.aiConsentLogs = aiConsentLogs;
        this.consents = consents;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Me get(long accountId) {
        return me(accounts.findById(accountId).orElseThrow(AccountException::gone));
    }

    /** 칸이 null이면 보내지 않은 것이라 그대로 두고, 빈 Optional이면 비운다 (API명세서 2장) */
    @Transactional
    public Me saveGoal(long accountId, Optional<Integer> targetScore, Optional<LocalDate> examDate, Optional<Integer> dailyCount) {
        checkGoal(targetScore, examDate, dailyCount);
        Account account = lockedAccount(accountId);
        account.markActive(SeoulDate.today(clock));
        LearningGoal goal = goals.findByAccountId(accountId)
                .orElseGet(() -> goals.save(new LearningGoal(accountId, clock.instant())));
        goal.change(
                targetScore == null ? goal.getTargetScore() : targetScore.orElse(null),
                examDate == null ? goal.getExamDate() : examDate.orElse(null),
                dailyCount == null ? goal.getDailyCount() : dailyCount.orElse(null),
                clock.instant());
        return me(account);
    }

    /** 켤 때만 읽은 글의 버전을 본다. 글을 불러오지 못해도 끌 수 있어야 한다 */
    @Transactional
    public Me saveAiConsent(long accountId, boolean agreed, String consentVersion) {
        if (agreed) {
            consents.requireCurrent(consentVersion);
        }
        Account account = lockedAccount(accountId);
        account.markActive(SeoulDate.today(clock));
        if (account.changeAiConsent(agreed, clock.instant())) {
            aiConsentLogs.save(new AiConsentLog(accountId, agreed, consentVersion, clock.instant()));
        }
        return me(account);
    }

    @Override
    @Transactional(readOnly = true)
    public StudyProfile getStudyProfile(long userId) {
        Account account = accounts.findById(userId).orElseThrow(AccountException::gone);
        Optional<LearningGoal> goal = goals.findByAccountId(userId);
        return new StudyProfile(
                goal.map(LearningGoal::getTargetScore).orElse(null),
                goal.map(LearningGoal::getExamDate).orElse(null),
                goal.map(LearningGoal::getDailyCount).orElse(null),
                account.getCreatedAt(),
                goal.map(LearningGoal::getUpdatedAt).orElse(null),
                account.getAiConsentedAt());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockAccount(long userId) {
        lockedAccount(userId);
    }

    private Account lockedAccount(long accountId) {
        return accounts.lock(accountId).orElseThrow(AccountException::gone);
    }

    /** 학습자였다가 관리자가 된 계정에는 목표가 남아 있을 수 있다. 관리자의 목표는 null이다 (API명세서 2장) */
    private Me me(Account account) {
        LearningGoal goal = account.getRole() == Role.LEARNER ? goals.findByAccountId(account.getId()).orElse(null) : null;
        return new Me(account, goal, SeoulDate.today(clock));
    }

    private void checkGoal(Optional<Integer> targetScore, Optional<LocalDate> examDate, Optional<Integer> dailyCount) {
        List<ErrorBody.Field> wrong = new ArrayList<>();
        if (targetScore != null && targetScore.filter(s -> s < 10 || s > 990 || s % 5 != 0).isPresent()) {
            wrong.add(new ErrorBody.Field("targetScore", "10~990 사이에서 5점 단위로 넣어 주세요."));
        }
        if (examDate != null && examDate.filter(d -> d.isBefore(SeoulDate.today(clock)) || d.getYear() > MAX_YEAR).isPresent()) {
            wrong.add(new ErrorBody.Field("examDate", "오늘이나 그 뒤의 날짜를 골라 주세요."));
        }
        if (dailyCount != null && dailyCount.filter(c -> !DAILY_COUNTS.contains(c)).isPresent()) {
            wrong.add(new ErrorBody.Field("dailyCount", "10, 20, 30 가운데 골라 주세요."));
        }
        if (!wrong.isEmpty()) {
            throw AccountException.invalid(wrong);
        }
    }
}
