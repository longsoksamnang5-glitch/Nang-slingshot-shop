package com.example.demo.Repository;

import com.example.demo.Entity.EmailVerificationCode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface EmailVerificationCodeRepository
        extends JpaRepository<EmailVerificationCode, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from EmailVerificationCode c where c.email = :email")
    Optional<EmailVerificationCode> lockByEmail(@Param("email") String email);

    @Modifying
    @Query("delete from EmailVerificationCode c where c.expiresAt <= :now")
    int deleteExpired(@Param("now") Instant now);
}
