package com.recommendfood.backend.member.internal.domain;

import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** 회원별 Apple refresh token 암호문과 복호화 메타데이터. */
@Entity
@Table(
        name = "member_apple_credentials",
        indexes = @Index(
                name = "idx_member_apple_credential_key_version",
                columnList = "key_version, member_id"
        )
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberAppleCredential {

    @Id
    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false, updatable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private MemberProfile member;

    @Column(
            name = "encrypted_refresh_token",
            nullable = false,
            length = 2048,
            columnDefinition = "VARBINARY(2048)"
    )
    private byte[] encryptedRefreshToken;

    @Column(
            name = "encryption_iv",
            nullable = false,
            length = 12,
            columnDefinition = "BINARY(12)"
    )
    private byte[] encryptionIv;

    @Column(name = "key_version", nullable = false, length = 50)
    private String keyVersion;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    private MemberAppleCredential(
            MemberProfile member,
            byte[] encryptedRefreshToken,
            byte[] encryptionIv,
            String keyVersion,
            Instant now
    ) {
        this.member = member;
        this.encryptedRefreshToken = copy(encryptedRefreshToken);
        this.encryptionIv = copy(encryptionIv);
        this.keyVersion = keyVersion;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /**
     * 회원에게 최초 Apple credential 암호문을 연결한다.
     *
     * @param member credential 소유 회원
     * @param encryptedRefreshToken authentication tag를 포함한 암호문
     * @param encryptionIv 96-bit GCM nonce
     * @param keyVersion 복호화 키 버전
     * @param now 생성 시각
     * @return 신규 credential 엔티티
     */
    public static MemberAppleCredential create(
            MemberProfile member,
            byte[] encryptedRefreshToken,
            byte[] encryptionIv,
            String keyVersion,
            Instant now
    ) {
        return new MemberAppleCredential(
                member,
                encryptedRefreshToken,
                encryptionIv,
                keyVersion,
                now
        );
    }

    /**
     * 재로그인 또는 키 교체로 발급된 최신 암호문으로 credential을 갱신한다.
     *
     * @param encryptedRefreshToken authentication tag를 포함한 새 암호문
     * @param encryptionIv 새 96-bit GCM nonce
     * @param keyVersion 새 암호화 키 버전
     * @param now 갱신 시각
     */
    public void update(
            byte[] encryptedRefreshToken,
            byte[] encryptionIv,
            String keyVersion,
            Instant now
    ) {
        this.encryptedRefreshToken = copy(encryptedRefreshToken);
        this.encryptionIv = copy(encryptionIv);
        this.keyVersion = keyVersion;
        this.updatedAt = now;
    }

    public UUID getMemberId() {
        return memberId;
    }

    public byte[] getEncryptedRefreshToken() {
        return copy(encryptedRefreshToken);
    }

    public byte[] getEncryptionIv() {
        return copy(encryptionIv);
    }

    public String getKeyVersion() {
        return keyVersion;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    private static byte[] copy(byte[] value) {
        return Arrays.copyOf(value, value.length);
    }
}
