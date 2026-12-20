package com.example.demo.Repository;

import com.example.demo.Entity.EmailAuthToken;
import com.example.demo.enums.EmailAuthPurpose;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface EmailAuthTokenRepository extends JpaRepository<EmailAuthToken, Long> {

    Optional<EmailAuthToken> findByUserIdAndPurpose(Long userId, EmailAuthPurpose purpose);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from EmailAuthToken t where t.user.id = :userId and t.purpose = :purpose")
    Optional<EmailAuthToken> lockByUserIdAndPurpose(@Param("userId") Long userId,
                                                    @Param("purpose") EmailAuthPurpose purpose);

    void deleteByUserIdAndPurpose(Long userId, EmailAuthPurpose purpose);
}
