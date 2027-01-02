package com.ready.toeic.learning.practice.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.LocalDate;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 한 번에 내는 문제들. 만든 뒤에는 바꾸지 않는다. */
@Entity
public class StudySet {

    /** 오늘의 학습의 순번. 자유 학습과 짧은 진단은 1부터다 */
    public static final int TODAY_SEQ = 0;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private long accountId;
    private LocalDate studyDate;
    private int seq;
    private int requestedCount;
    private String pickedBy;

    @JdbcTypeCode(SqlTypes.JSON)
    private List<TypeReason> pickReason;

    private String ruleVersion;

    protected StudySet() {
    }

    /** M1의 오늘의 학습은 늘 규칙으로 고른다 (D-039) */
    public static StudySet today(long accountId, LocalDate day, int requestedCount, List<TypeReason> reasons, String ruleVersion) {
        StudySet set = new StudySet();
        set.accountId = accountId;
        set.studyDate = day;
        set.seq = TODAY_SEQ;
        set.requestedCount = requestedCount;
        set.pickedBy = "RULE";
        set.pickReason = List.copyOf(reasons);
        set.ruleVersion = ruleVersion;
        return set;
    }

    public Long getId() {
        return id;
    }

    public LocalDate getStudyDate() {
        return studyDate;
    }

    public int getRequestedCount() {
        return requestedCount;
    }

    public String getPickedBy() {
        return pickedBy;
    }

    /** 이유를 남기지 않은 세트면 빈 목록이다 */
    public List<TypeReason> getPickReason() {
        return pickReason == null ? List.of() : pickReason;
    }

    /** pick_reason에 JSON으로 저장한다. 칸 이름을 바꾸면 지난 세트를 읽지 못한다 */
    public record TypeReason(long typeId, int count, String reason, int solved, int correct) {
    }
}
