package com.recommendfood.backend.member.internal.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.common.AuthProperties;
import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.domain.MemberRefreshToken;
import com.recommendfood.backend.member.internal.domain.RefreshTokenRevocationReason;
import com.recommendfood.backend.member.internal.records.AuthTokenPair;
import com.recommendfood.backend.member.internal.records.DeviceSessionInfo;
import com.recommendfood.backend.member.internal.repository.MemberRefreshTokenRepository;
import lombok.RequiredArgsConstructor;

/**
 * Refresh Token을 발급·회전·폐기합니다.
 * 원문은 클라이언트에만 반환하고 서버에는 SHA-256 해시만 저장합니다.
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int TOKEN_BYTES = 32;

    private final MemberRefreshTokenRepository repository;
    private final JwtTokenService jwtTokenService;
    private final Clock clock;
    private final AuthProperties authProperties;

    @Transactional
    public AuthTokenPair issue(MemberProfile member, DeviceSessionInfo device) {
        return createTokenPair(member, device, UUID.randomUUID());
    }

    /** 같은 원본 토큰의 동시 rotation은 repository의 행 잠금으로 직렬화됩니다. */
    @Transactional(noRollbackFor = RefreshTokenReuseException.class)
    public AuthTokenPair rotate(String rawToken) {
        MemberRefreshToken stored = repository.findByTokenHashForUpdate(hash(rawToken))
                .orElseThrow(() -> new ApiAuthenticationException("Refresh token이 올바르지 않습니다."));
        Instant now = Instant.now(clock);

        if (stored.getRevocationReason() == RefreshTokenRevocationReason.ROTATED) {
            repository.findAllByTokenFamilyIdForUpdate(stored.getTokenFamilyId())
                    .forEach(token -> token.revoke(now, RefreshTokenRevocationReason.REUSE_DETECTED));
            throw new RefreshTokenReuseException();
        }
        if (!stored.isUsableAt(now)) {
            throw new ApiAuthenticationException("Refresh token이 만료되었거나 폐기되었습니다.");
        }

        stored.revoke(now, RefreshTokenRevocationReason.ROTATED);
        return createTokenPair(
                stored.getMember(),
                new DeviceSessionInfo(stored.getDeviceId(), stored.getPlatform()),
                stored.getTokenFamilyId()
        );
    }

    @Transactional
    public void revoke(String rawToken) {
        repository.findByTokenHash(hash(rawToken))
                .ifPresent(token -> token.revoke(Instant.now(clock), RefreshTokenRevocationReason.LOGOUT));
    }

    @Transactional
    public void revokeAllForMember(UUID memberId, RefreshTokenRevocationReason reason) {
        Instant now = Instant.now(clock);
        repository.findAllByMemberId(memberId).forEach(token -> token.revoke(now, reason));
    }

    private AuthTokenPair createTokenPair(MemberProfile member, DeviceSessionInfo device, UUID tokenFamilyId) {
        String rawToken = randomToken();
        Instant now = Instant.now(clock);
        repository.save(MemberRefreshToken.create(
                member,
                hash(rawToken),
                tokenFamilyId,
                device.deviceId(),
                device.platform(),
                now,
                now.plus(authProperties.refreshTokenExpireTime())
        ));
        return new AuthTokenPair(
                jwtTokenService.issueAccessToken(member.getId()),
                rawToken,
                authProperties.accessTokenExpireTime().toSeconds(),
                authProperties.refreshTokenExpireTime().toSeconds()
        );
    }

    private String randomToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception exception) {
            throw new IllegalStateException("Refresh token을 처리할 수 없습니다.", exception);
        }
    }
}
