package com.recommendfood.backend.member.internal.application;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.member.internal.domain.MemberAppleCredential;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.repository.MemberAppleCredentialRepository;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

import lombok.RequiredArgsConstructor;

/** Apple refresh token 암호문의 저장, 갱신과 복호화를 담당하는 서비스. */
@Service
@RequiredArgsConstructor
class AppleCredentialService {
    private final MemberAppleCredentialRepository credentialRepository;
    private final MemberProfileRepository memberRepository;
    private final AppleRefreshTokenCipher refreshTokenCipher;
    private final Clock clock;

    /**
     * 회원의 Apple refresh token을 암호화해 신규 저장하거나 최신 값으로 교체한다.
     *
     * @param member Apple credential 소유 회원
     * @param refreshToken Apple token API가 발급한 refresh token 원문
     */
    @Transactional
    void store(MemberProfile member, String refreshToken) {
        MemberProfile lockedMember = memberRepository.findByIdForUpdate(member.getId())
                .orElseThrow(() -> new IllegalStateException("Apple credential 소유 회원을 찾을 수 없습니다."));
        EncryptedAppleRefreshToken encrypted = refreshTokenCipher.encrypt(
                lockedMember.getId(),
                refreshToken
        );
        var credential = credentialRepository.findById(lockedMember.getId())
                .map(existing -> {
                    existing.update(
                            encrypted.ciphertext(),
                            encrypted.iv(),
                            encrypted.keyVersion(),
                            clock.instant()
                    );
                    return existing;
                })
                .orElseGet(() -> MemberAppleCredential.create(
                        lockedMember,
                        encrypted.ciphertext(),
                        encrypted.iv(),
                        encrypted.keyVersion(),
                        clock.instant()
                ));
        credentialRepository.save(credential);
    }

    /**
     * 회원 credential에 저장된 Apple refresh token을 복호화한다.
     *
     * @param memberId credential 소유 회원 ID
     * @return credential이 존재하면 복호화한 refresh token
     */
    @Transactional(readOnly = true)
    Optional<String> findRefreshToken(UUID memberId) {
        return credentialRepository.findById(memberId)
                .map(credential -> refreshTokenCipher.decrypt(
                        memberId,
                        new EncryptedAppleRefreshToken(
                                credential.getEncryptedRefreshToken(),
                                credential.getEncryptionIv(),
                                credential.getKeyVersion()
                        )
                ));
    }

    /** credential 행을 삭제하고 동일 암호문을 철회 outbox 생성용 자료로 반환한다. */
    @Transactional
    Optional<AppleCredentialForRevocation> takeForRevocation(UUID memberId) {
        return credentialRepository.findById(memberId)
                .map(credential -> {
                    var material = new AppleCredentialForRevocation(
                            memberId,
                            credential.getEncryptedRefreshToken(),
                            credential.getEncryptionIv(),
                            credential.getKeyVersion()
                    );
                    credentialRepository.delete(credential);
                    return material;
                });
    }

}
