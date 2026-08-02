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
 * 로그인 세션의 Refresh Token을 발급·회전·폐기하는 서비스입니다.
 *
 * <p>Refresh Token 원문은 발급 응답으로 한 번만 반환하며 서버에는 SHA-256 해시만
 * 저장합니다. 한 기기에서 rotation으로 이어진 토큰은 같은 패밀리 식별자를 공유하므로,
 * 이미 교체된 토큰의 재사용이 감지되면 패밀리 전체를 폐기할 수 있습니다.</p>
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

    /**
     * 회원과 기기 정보를 사용해 새로운 로그인 세션의 토큰 쌍을 발급합니다.
     *
     * <p>새 토큰 패밀리를 생성하고 Refresh Token 해시를 저장한 뒤 Access Token과
     * Refresh Token 원문을 함께 반환합니다.</p>
     *
     * @param member 토큰을 발급할 회원
     * @param device 세션을 식별할 기기 및 플랫폼 정보
     * @return 발급된 Access Token과 Refresh Token 및 각 만료 시간
     */
    @Transactional
    public AuthTokenPair issue(MemberProfile member, DeviceSessionInfo device) {
        return createTokenPair(member, device, UUID.randomUUID());
    }

    /**
     * 유효한 Refresh Token을 폐기하고 같은 패밀리에 속하는 새 토큰 쌍으로 교체합니다.
     *
     * <p>같은 원본 토큰의 동시 요청은 해시 조회의 비관적 쓰기 잠금으로 직렬화합니다.
     * 이미 {@link RefreshTokenRevocationReason#ROTATED} 처리된 토큰이 다시 제출되면 재사용으로
     * 판단하여 패밀리 전체를 {@link RefreshTokenRevocationReason#REUSE_DETECTED}로 폐기합니다.
     * 이 폐기 결과는 재사용 예외가 발생해도 커밋되어야 하므로 해당 예외를 rollback 대상에서
     * 제외합니다.</p>
     *
     * @param rawToken 클라이언트가 제출한 Refresh Token 원문
     * @return 기존 기기 정보와 토큰 패밀리를 승계해 새로 발급된 토큰 쌍
     * @throws RefreshTokenReuseException 이미 교체된 Refresh Token의 재사용이 감지된 경우
     * @throws ApiAuthenticationException 토큰이 없거나 만료 또는 폐기되어 사용할 수 없는 경우
     */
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

    /**
     * 로그아웃 요청에 사용된 Refresh Token을 폐기합니다.
     *
     * <p>일치하는 토큰이 없어도 성공하는 멱등 연산이며, 조회에는 행 잠금을 사용하지 않습니다.</p>
     *
     * @param rawToken 폐기할 Refresh Token 원문
     */
    @Transactional
    public void revoke(String rawToken) {
        repository.findByTokenHash(hash(rawToken))
                .ifPresent(token -> token.revoke(Instant.now(clock), RefreshTokenRevocationReason.LOGOUT));
    }

    /**
     * 회원이 보유한 모든 Refresh Token을 지정된 사유로 폐기합니다.
     *
     * @param memberId 전체 세션을 폐기할 회원 식별자
     * @param reason 계정 탈퇴나 보안 초기화 등 전체 폐기 사유
     */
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
