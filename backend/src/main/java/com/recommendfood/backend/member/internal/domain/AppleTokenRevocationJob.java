package com.recommendfood.backend.member.internal.domain;

import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 회원 탈퇴와 분리해 재시도할 Apple refresh token 철회 작업. */
@Entity
@Table(
        name = "apple_token_revocation_jobs",
        indexes = @Index(
                name = "idx_apple_token_revocation_due",
                columnList = "status, next_attempt_at, id"
        ),
        uniqueConstraints = @UniqueConstraint(
                name = "uk_apple_token_revocation_member",
                columnNames = "member_id"
        )
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AppleTokenRevocationJob {
    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @Column(name = "encrypted_refresh_token", nullable = false, columnDefinition = "VARBINARY(2048)")
    private byte[] encryptedRefreshToken;

    @Column(name = "encryption_iv", nullable = false, columnDefinition = "BINARY(12)")
    private byte[] encryptionIv;

    @Column(name = "key_version", nullable = false, length = 50)
    private String keyVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AppleTokenRevocationStatus status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    private AppleTokenRevocationJob(
            UUID memberId,
            byte[] encryptedRefreshToken,
            byte[] encryptionIv,
            String keyVersion,
            Instant now
    ) {
        this.memberId = memberId;
        this.encryptedRefreshToken = copy(encryptedRefreshToken);
        this.encryptionIv = copy(encryptionIv);
        this.keyVersion = keyVersion;
        this.status = AppleTokenRevocationStatus.PENDING;
        this.attemptCount = 0;
        this.nextAttemptAt = now;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** 탈퇴한 회원의 암호화 credential로 즉시 실행 가능한 철회 작업을 생성한다. */
    public static AppleTokenRevocationJob create(
            UUID memberId,
            byte[] encryptedRefreshToken,
            byte[] encryptionIv,
            String keyVersion,
            Instant now
    ) {
        return new AppleTokenRevocationJob(
                memberId, encryptedRefreshToken, encryptionIv, keyVersion, now
        );
    }

    public UUID getId() { return id; }
    public UUID getMemberId() { return memberId; }
    public byte[] getEncryptedRefreshToken() { return copy(encryptedRefreshToken); }
    public byte[] getEncryptionIv() { return copy(encryptionIv); }
    public String getKeyVersion() { return keyVersion; }
    public AppleTokenRevocationStatus getStatus() { return status; }
    public int getAttemptCount() { return attemptCount; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public Instant getLastAttemptAt() { return lastAttemptAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    private static byte[] copy(byte[] value) {
        return Arrays.copyOf(value, value.length);
    }
}
