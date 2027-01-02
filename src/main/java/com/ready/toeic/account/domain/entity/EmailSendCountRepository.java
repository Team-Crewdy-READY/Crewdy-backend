package com.ready.toeic.account.domain.entity;

import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface EmailSendCountRepository extends JpaRepository<EmailSendCount, Long> {

    /** 그날의 줄이 없으면 0으로 만든다. {@link #increase}와 한 트랜잭션에서 부르면 동시에 청한 사람끼리 서로 기다리다 오류가 난다 (deadlock) */
    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
            insert into email_send_count (count_date, kind, ip, sent_count) values (:date, :kind, :ip, 0)
            on duplicate key update sent_count = sent_count""")
    void addRow(LocalDate date, String kind, String ip);

    /** 한도에 닿았으면 올리지 않고 0을 준다. 줄이 먼저 있어야 한다 */
    @Modifying
    @Query("""
            update EmailSendCount c set c.sentCount = c.sentCount + 1
            where c.countDate = :date and c.kind = :kind and c.ip = :ip and c.sentCount < :max""")
    int increase(LocalDate date, String kind, String ip, int max);

    /** 그날 가입과 재설정으로 받은 수. IP의 줄은 같은 요청을 한 번 더 센 것이라 뺀다 */
    @Query("select coalesce(sum(c.sentCount), 0) from EmailSendCount c where c.countDate = :date and c.ip = ''")
    long total(LocalDate date);

    @Transactional
    @Modifying
    @Query("delete from EmailSendCount c where c.countDate < :today")
    void deleteBefore(LocalDate today);
}
