package com.recommendfood.backend.member.internal.application;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.common.AuthProperties;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.domain.MemberRefreshToken;
import com.recommendfood.backend.member.internal.repository.MemberRefreshTokenRepository;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock MemberRefreshTokenRepository repository;
    @Mock JwtTokenService jwtTokenService;
    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(
                repository,
                jwtTokenService,
                Clock.fixed(Instant.parse("2026-07-11T00:00:00Z"), ZoneOffset.UTC),
                new AuthProperties("test-secret", Duration.ofMinutes(30), Duration.ofDays(30))
        );
    }

    @DisplayName("토큰 회전은 비관적 잠금 조회만 사용한다")
    @Test
    void rotateUsesPessimisticLockLookupOnly() {
        MemberProfile member = MemberProfile.create("google", "external", "user@example.com", null, "회원", null, null);
        Instant now = Instant.now();
        MemberRefreshToken token = MemberRefreshToken.create(member, "hash", UUID.randomUUID(), "device", "android", now, now.plusSeconds(3600));
        given(repository.findByTokenHashForUpdate(anyString())).willReturn(Optional.of(token));
        given(jwtTokenService.issueAccessToken(member.getId())).willReturn("access-token");

        service.rotate("refresh-token");

        verify(repository).findByTokenHashForUpdate(anyString());
        verify(repository, never()).findByTokenHash(anyString());
    }

    @DisplayName("로그아웃은 잠금 없는 일반 토큰 조회를 사용한다")
    @Test
    void logoutUsesRegularLookupOnly() {
        given(repository.findByTokenHash(anyString())).willReturn(Optional.empty());

        service.revoke("refresh-token");

        verify(repository).findByTokenHash(anyString());
        verify(repository, never()).findByTokenHashForUpdate(anyString());
    }

    @DisplayName("회전된 토큰 재사용 시 같은 패밀리의 활성 토큰을 모두 폐기한다")
    @Test
    void reusedRotatedTokenRevokesWholeTokenFamily() {
        MemberProfile member = MemberProfile.create("google", "external", "user@example.com", null, "회원", null, null);
        Instant now = Instant.now();
        UUID familyId = UUID.randomUUID();
        MemberRefreshToken rotated = MemberRefreshToken.create(member, "old", familyId, "device", "android", now, now.plusSeconds(3600));
        rotated.revoke(now.plusSeconds(1), com.recommendfood.backend.member.internal.domain.RefreshTokenRevocationReason.ROTATED);
        MemberRefreshToken active = MemberRefreshToken.create(member, "new", familyId, "device", "android", now, now.plusSeconds(3600));
        given(repository.findByTokenHashForUpdate(anyString())).willReturn(Optional.of(rotated));
        given(repository.findAllByTokenFamilyIdForUpdate(familyId)).willReturn(List.of(rotated, active));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.rotate("reused-token"))
                .isInstanceOf(RefreshTokenReuseException.class);

        org.assertj.core.api.Assertions.assertThat(active.getRevocationReason())
                .isEqualTo(com.recommendfood.backend.member.internal.domain.RefreshTokenRevocationReason.REUSE_DETECTED);
        verify(repository).findAllByTokenFamilyIdForUpdate(familyId);
    }
}
