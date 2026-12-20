package com.example.demo.Entity;

import com.example.demo.enums.EmailAuthPurpose;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "email_auth_tokens",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_email_auth_token_user_purpose",
                columnNames = {"user_id", "purpose"}))
public class EmailAuthToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private ApplicationUser user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EmailAuthPurpose purpose;

    @Column(name = "token_hash", nullable = false, length = 100)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_sent_at", nullable = false)
    private Instant lastSentAt;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        if (lastSentAt == null) {
            lastSentAt = createdAt;
        }
    }

    public Long getId() { return id; }
    public ApplicationUser getUser() { return user; }
    public void setUser(ApplicationUser user) { this.user = user; }
    public EmailAuthPurpose getPurpose() { return purpose; }
    public void setPurpose(EmailAuthPurpose purpose) { this.purpose = purpose; }
    public String getTokenHash() { return tokenHash; }
    public void setTokenHash(String tokenHash) { this.tokenHash = tokenHash; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastSentAt() { return lastSentAt; }
    public void setLastSentAt(Instant lastSentAt) { this.lastSentAt = lastSentAt; }
    public int getAttemptCount() { return attemptCount; }
    public void setAttemptCount(int attemptCount) { this.attemptCount = attemptCount; }
}
