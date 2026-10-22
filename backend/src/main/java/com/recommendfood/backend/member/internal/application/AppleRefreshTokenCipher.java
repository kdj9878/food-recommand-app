package com.recommendfood.backend.member.internal.application;

import java.security.SecureRandom;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.recommendfood.common.security.AppleCredentialCipher;
import com.recommendfood.common.security.EncryptedAppleCredential;

/** Apple refresh token을 회원별 AES-256-GCM 암호문으로 변환하는 구성 요소. */
@Component
class AppleRefreshTokenCipher {
    private final AppleCredentialCipher cipher;

    @Autowired
    AppleRefreshTokenCipher(AppleCredentialEncryptionProperties properties) {
        this(properties, new SecureRandom());
    }

    AppleRefreshTokenCipher(AppleCredentialEncryptionProperties properties, SecureRandom secureRandom) {
        this.cipher = new AppleCredentialCipher(
                properties.activeKeyVersion(),
                properties.keys(),
                secureRandom
        );
        this.cipher.validateEncryptionConfiguration();
    }

    /**
     * Apple refresh token을 활성 키로 암호화한다.
     *
     * @param memberId credential 소유 회원 ID
     * @param refreshToken Apple에서 발급한 refresh token 원문
     * @return DB 저장용 암호문, nonce와 키 버전
     * @throws IllegalArgumentException 회원 ID 또는 token이 유효하지 않은 경우
     * @throws IllegalStateException 암호화 설정이 없거나 올바르지 않은 경우
     */
    EncryptedAppleRefreshToken encrypt(UUID memberId, String refreshToken) {
        EncryptedAppleCredential encrypted = cipher.encrypt(memberId, refreshToken);
        return new EncryptedAppleRefreshToken(
                encrypted.ciphertext(),
                encrypted.iv(),
                encrypted.keyVersion()
        );
    }

    /**
     * 저장된 Apple refresh token을 레코드의 키 버전으로 복호화한다.
     *
     * @param memberId credential 소유 회원 ID
     * @param encryptedToken DB에서 조회한 암호문 정보
     * @return Apple refresh token 원문
     * @throws IllegalArgumentException 입력 구조가 유효하지 않은 경우
     * @throws IllegalStateException 키를 찾지 못하거나 인증·복호화에 실패한 경우
     */
    String decrypt(UUID memberId, EncryptedAppleRefreshToken encryptedToken) {
        return cipher.decrypt(memberId, new EncryptedAppleCredential(
                encryptedToken.ciphertext(),
                encryptedToken.iv(),
                encryptedToken.keyVersion()
        ));
    }
}
