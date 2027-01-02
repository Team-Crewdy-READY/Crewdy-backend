package com.ready.toeic.account.domain.entity;

import com.ready.toeic.account.domain.CodePurpose;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;

/** 메일로 보낸 인증번호. 이메일과 쓰임마다 한 줄이고 원문은 두지 않는다 */
@Entity
public class EmailCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String email;

    @Enumerated(EnumType.STRING)
    private CodePurpose purpose;

    private String codeHash;
    private Instant expiresAt;

    /** 넣어 본 횟수. 맞히면 줄을 지우므로 남은 것은 틀린 횟수다 */
    private int failCount;

    protected EmailCode() {
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getCodeHash() {
        return codeHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
