package com.ready.toeic.account.application.service;

import com.ready.toeic.account.domain.entity.Account;
import com.ready.toeic.account.domain.entity.LearningGoal;
import java.time.LocalDate;

/** @param goal 목표를 한 번도 저장하지 않았으면 null */
public record Me(Account account, LearningGoal goal, LocalDate today) {
}
