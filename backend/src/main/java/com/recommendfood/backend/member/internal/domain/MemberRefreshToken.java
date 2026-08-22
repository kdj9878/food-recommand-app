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
                @Index(name = "idx_member_refresh_token_family", columnList = "token_family_id"),
                @Index(
                        name = "idx_member_refresh_token_retention",
                        columnList = "expires_at, revoked_at, id"
                )
        },
        uniqueConstraints = @UniqueConstraint(
                name = "uk_member_refresh_token_hash",
                columnNames = "token_hash"
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberRefreshToken {

    /**
     * 서버가 생성한 Refresh Token 레코드 식별자
     */
    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    /**
     * Refresh Token을 소유한 회원 프로필
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private MemberProfile member;

    /**
     * 원문 대신 저장하는 Refresh Token SHA-256 해시
     */
    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    /**
     * rotation 과정에서 같은 계보에 속하는 토큰 가족 식별자
     */
    @Column(name = "token_family_id", nullable = false, updatable = false)
    private UUID tokenFamilyId;

    /**
     * 토큰이 발급된 클라이언트 기기 식별자
     */
    @Column(name = "device_id", nullable = false, length = 100)
    private String deviceId;

    /**
     * 토큰이 발급된 클라이언트 플랫폼
     */
    @Column(nullable = false, length = 30)
    private String platform;

    /**
     * Refresh Token 만료 시각
     */
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    /**
     * Refresh Token 레코드 생성 시각
     */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * rotation 또는 폐기로 토큰을 마지막 사용한 시각
     */
    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    /**
     * Refresh Token이 폐기된 시각
     */
    @Column(name = "revoked_at")
    private Instant revokedAt;

    /**
     * Refresh Token을 최초 폐기한 사유
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "revocation_reason", length = 30)
    private RefreshTokenRevocationReason revocationReason;

    /**
     * 한 기기 로그인 세션의 신규 Refresh Token 레코드를 생성한다.
     *
     * @param member 토큰을 소유한 회원
     * @param tokenHash Refresh Token SHA-256 해시
     * @param tokenFamilyId rotation 계보 식별자
     * @param deviceId 클라이언트 기기 식별자
     * @param platform 클라이언트 플랫폼
     * @param createdAt 토큰 생성 시각
     * @param expiresAt 토큰 만료 시각
     * @return 사용 가능한 신규 Refresh Token 레코드
     */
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

    /**
     * 지정한 시각에 토큰을 사용할 수 있는지 확인한다.
     *
     * @param now 사용 가능 여부를 판단할 서버 시각
     * @return 폐기되지 않았고 만료 시각 전이면 {@code true}
     */
    public boolean isUsableAt(Instant now) {
        return revokedAt == null && expiresAt.isAfter(now);
    }

    /**
     * Refresh Token을 폐기하고 마지막 사용 시각과 최초 폐기 사유를 기록한다.
     *
     * <p>이미 폐기된 토큰은 감사 이력 보존을 위해 최초 시각과 사유를 덮어쓰지 않는다.</p>
     *
     * @param now 토큰을 폐기한 서버 시각
     * @param reason 최초 폐기 사유
     */
    public void revoke(Instant now, RefreshTokenRevocationReason reason) {
        if (revokedAt != null) {
            return;
        }
        revokedAt = now;
        lastUsedAt = now;
        revocationReason = reason;
    }
}
