package com.recommendfood.backend.member.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

class MemberRefreshTokenTest {

    @DisplayName("토큰 폐기 시각과 폐기 사유를 기록한다")
    @Test
    void revokeRecordsTimeAndReason() {
        Instant createdAt = Instant.parse("2026-07-01T00:00:00Z");
        Instant revokedAt = Instant.parse("2026-07-02T00:00:00Z");
        MemberRefreshToken token = MemberRefreshToken.create(
                null, "hash", UUID.randomUUID(), "device", "android", createdAt, createdAt.plusSeconds(3600)
        );

        token.revoke(revokedAt, RefreshTokenRevocationReason.ROTATED);

        assertThat(token.getRevokedAt()).isEqualTo(revokedAt);
        assertThat(token.getLastUsedAt()).isEqualTo(revokedAt);
        assertThat(token.getRevocationReason()).isEqualTo(RefreshTokenRevocationReason.ROTATED);
    }

    @DisplayName("이미 폐기된 토큰은 최초 폐기 시각과 사유를 보존한다")
    @Test
    void revokePreservesFirstRevocationReason() {
        Instant createdAt = Instant.parse("2026-07-01T00:00:00Z");
        Instant rotatedAt = Instant.parse("2026-07-02T00:00:00Z");
        MemberRefreshToken token = MemberRefreshToken.create(
                null, "hash", UUID.randomUUID(), "device", "ios", createdAt, createdAt.plusSeconds(3600)
        );

        token.revoke(rotatedAt, RefreshTokenRevocationReason.ROTATED);
        token.revoke(rotatedAt.plusSeconds(10), RefreshTokenRevocationReason.LOGOUT);

        assertThat(token.getRevokedAt()).isEqualTo(rotatedAt);
        assertThat(token.getRevocationReason()).isEqualTo(RefreshTokenRevocationReason.ROTATED);
    }
}
