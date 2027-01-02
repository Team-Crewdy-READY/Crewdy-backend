package com.ready.toeic.account.domain.entity;

import com.ready.toeic.global.security.Role;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import java.time.LocalDate;

@Entity
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String email;

    /** 간편 로그인으로만 가입했으면 비어 있다 (D-093) */
    private String passwordHash;

    private String name;

    @Enumerated(EnumType.STRING)
    private Role role;

    private Instant consentedAt;
    private String consentVersion;

    /** 비어 있으면 AI 분석에 동의하지 않은 것이다 */
    private Instant aiConsentedAt;

    private LocalDate lastActiveOn;
    private Instant deletionNotifiedAt;
    private Instant createdAt;

    protected Account() {
    }

    /** 이메일로 가입한 학습자. 관리자는 가입으로 만들 수 없다 (D-025) */
    public Account(String email, String passwordHash, String name, String consentVersion, Instant now) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.name = name;
        this.role = Role.LEARNER;
        this.consentedAt = now;
        this.consentVersion = consentVersion;
        this.createdAt = now;
    }

    /** 본인이 시작한 활동을 한 날. 다시 썼으므로 삭제를 알린 시각을 비운다 (D01 자동 삭제) */
    public void markActive(LocalDate today) {
        lastActiveOn = today;
        deletionNotifiedAt = null;
    }

    /** 이미 그 값이면 시각을 바꾸지 않고 false를 준다 */
    public boolean changeAiConsent(boolean agreed, Instant now) {
        if (agreed == hasAiConsent()) {
            return false;
        }
        aiConsentedAt = agreed ? now : null;
        return true;
    }

    public boolean hasAiConsent() {
        return aiConsentedAt != null;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getName() {
        return name;
    }

    public Role getRole() {
        return role;
    }

    public Instant getAiConsentedAt() {
        return aiConsentedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
