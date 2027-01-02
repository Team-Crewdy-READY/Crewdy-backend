package com.ready.toeic.account.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;

/** AI 분석 동의가 바뀔 때마다 한 줄. 고치지 않는다 */
@Entity
public class AiConsentLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long accountId;
    private boolean agreed;

    /** 끌 때는 비운다 */
    private String consentVersion;

    private Instant changedAt;

    protected AiConsentLog() {
    }

    public AiConsentLog(long accountId, boolean agreed, String consentVersion, Instant changedAt) {
        this.accountId = accountId;
        this.agreed = agreed;
        this.consentVersion = agreed ? consentVersion : null;
        this.changedAt = changedAt;
    }
}
