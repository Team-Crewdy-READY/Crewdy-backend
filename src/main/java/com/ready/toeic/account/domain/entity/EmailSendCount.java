package com.ready.toeic.account.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.LocalDate;

/** 하루에 받은 메일 요청의 수 (D-094) */
@Entity
public class EmailSendCount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDate countDate;

    /** SIGNUP, RESET, IP */
    private String kind;

    /** kind가 IP가 아니면 빈 글자 */
    private String ip;

    private int sentCount;

    protected EmailSendCount() {
    }
}
