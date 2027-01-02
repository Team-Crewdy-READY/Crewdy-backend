package com.ready.toeic.account.domain.entity;

import com.ready.toeic.global.security.Role;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByEmail(String email);

    @Query("select a.role from Account a where a.id = :id")
    Optional<Role> findRole(long id);

    @Query("select a.passwordHash from Account a where a.id = :id")
    Optional<String> findPasswordHash(long id);

    /** 목표, 동의, 세트 열기, 탈퇴가 서로 기다리게 계정 행을 잠근다 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> lock(long id);

    /** 마지막으로 쓴 날. 하루에 한 번만 고치고, 다시 썼으므로 삭제를 알린 시각을 비운다 (D01 자동 삭제) */
    @Transactional
    @Modifying
    @Query("""
            update Account a set a.lastActiveOn = :today, a.deletionNotifiedAt = null
            where a.id = :id and (a.lastActiveOn is null or a.lastActiveOn < :today)""")
    void markActive(long id, LocalDate today);

    @Modifying
    @Query("update Account a set a.passwordHash = :passwordHash where a.id = :id")
    void changePassword(long id, String passwordHash);
}
