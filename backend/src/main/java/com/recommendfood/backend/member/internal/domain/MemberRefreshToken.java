package com.recommendfood.backend.member.internal.domain;

import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 한 기기의 로그인 세션에 발급된 Refresh Token입니다.
 * tokenHash는 원문이 아닌 SHA-256 해시이며, 같은 rotation 계보는 tokenFamilyId를 공유합니다.
 */
@Entity
@Table(
        name = "member_refresh_tokens",
        indexes = {
                @Index(name = "idx_member_refresh_token_member", columnList = "member_id"),
                @Index(name = "idx_member_refresh_token_family", columnList = "token_family_id")
        },
        uniqueConstraints = @UniqueConstraint(
                name = "uk_member_refresh_token_hash",
                columnNames = "token_hash"
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberRefreshToken {
    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private MemberProfile member;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "token_family_id", nullable = false, updatable = false)
    private UUID tokenFamilyId;

    @Column(name = "device_id", nullable = false, length = 100)
    private String deviceId;

    @Column(nullable = false, length = 30)
    private String platform;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "revocation_reason", length = 30)
    private RefreshTokenRevocationReason revocationReason;

    public static MemberRefreshToken create(
            MemberProfile member,
            String tokenHash,
            UUID tokenFamilyId,
            String deviceId,
            String platform,
            Instant createdAt,
            Instant expiresAt
    ) {
        MemberRefreshToken token = new MemberRefreshToken();
        token.member = member;
        token.tokenHash = tokenHash;
        token.tokenFamilyId = tokenFamilyId;
        token.deviceId = deviceId;
        token.platform = platform;
        token.createdAt = createdAt;
        token.expiresAt = expiresAt;
        return token;
    }

    public boolean isUsableAt(Instant now) {
        return revokedAt == null && expiresAt.isAfter(now);
    }

    /** 최초 폐기 원인은 감사 이력을 위해 덮어쓰지 않습니다. */
    public void revoke(Instant now, RefreshTokenRevocationReason reason) {
        if (revokedAt != null) {
            return;
        }
        revokedAt = now;
        lastUsedAt = now;
        revocationReason = reason;
    }
}
