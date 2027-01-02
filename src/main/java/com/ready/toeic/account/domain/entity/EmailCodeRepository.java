package com.ready.toeic.account.domain.entity;

import com.ready.toeic.account.domain.CodePurpose;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface EmailCodeRepository extends JpaRepository<EmailCode, Long> {

    Optional<EmailCode> findByEmailAndPurpose(String email, CodePurpose purpose);

    /** 새 번호로 바꾼다. 앞의 번호는 못 쓰게 되고 틀린 횟수도 처음부터 센다 */
    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
            insert into email_code (email, purpose, code_hash, expires_at, fail_count) values (:email, :purpose, :codeHash, :expiresAt, 0)
            on duplicate key update email = :email, code_hash = :codeHash, expires_at = :expiresAt, fail_count = 0""")
    void replace(String email, String purpose, String codeHash, Instant expiresAt);

    /** 한 번 넣어 본 것으로 센다. 이미 다 썼거나 그사이 새 번호로 바뀌었으면 0이다 */
    @Transactional
    @Modifying
    @Query("update EmailCode c set c.failCount = c.failCount + 1 where c.id = :id and c.codeHash = :codeHash and c.failCount < :max")
    int countTry(long id, String codeHash, int max);

    /** 쓴 번호를 지운다. 동시에 두 번 쓰면 하나만 1이다 */
    @Transactional
    @Modifying
    @Query("delete from EmailCode c where c.id = :id and c.codeHash = :codeHash")
    int consume(long id, String codeHash);

    @Transactional
    @Modifying
    @Query("delete from EmailCode c where c.expiresAt < :before")
    void deleteExpired(Instant before);
}
