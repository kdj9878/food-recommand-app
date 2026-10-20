package com.recommendfood.backend.member.internal.application;

import static com.recommendfood.common.utils.TextUtils.isBlank;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Apple refresh token을 회원별 AES-256-GCM 암호문으로 변환하는 구성 요소. */
@Component
class AppleRefreshTokenCipher {
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String KEY_ALGORITHM = "AES";
    private static final int AES_256_KEY_BYTES = 32;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int MAX_CIPHERTEXT_BYTES = 2048;
    private static final Pattern KEY_VERSION_PATTERN = Pattern.compile("[A-Za-z0-9._-]{1,50}");
    private static final String AAD_CONTEXT = "member_apple_credentials";

    private final String activeKeyVersion;
    private final String configuredKeys;
    private final SecureRandom secureRandom;

    @Autowired
    AppleRefreshTokenCipher(AppleCredentialEncryptionProperties properties) {
        this(properties, new SecureRandom());
    }

    AppleRefreshTokenCipher(AppleCredentialEncryptionProperties properties, SecureRandom secureRandom) {
        this.activeKeyVersion = properties.activeKeyVersion();
        this.configuredKeys = properties.keys();
        this.secureRandom = secureRandom;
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
        if (memberId == null || isBlank(refreshToken)) {
            throw new IllegalArgumentException("Apple credential 암호화 입력이 올바르지 않습니다.");
        }

        byte[] plaintext = refreshToken.getBytes(StandardCharsets.UTF_8);
        if (plaintext.length + TAG_BITS / Byte.SIZE > MAX_CIPHERTEXT_BYTES) {
            throw new IllegalArgumentException("Apple refresh token이 저장 가능한 길이를 초과했습니다.");
        }

        SecretKey key = resolveKey(activeKeyVersion);
        byte[] iv = new byte[IV_BYTES];
        secureRandom.nextBytes(iv);

        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(aad(memberId, activeKeyVersion));
            byte[] ciphertext = cipher.doFinal(plaintext);
            return new EncryptedAppleRefreshToken(ciphertext, iv, activeKeyVersion);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Apple credential을 암호화할 수 없습니다.", exception);
        }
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
        validateEncryptedInput(memberId, encryptedToken);
        SecretKey key = resolveKey(encryptedToken.keyVersion());

        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, encryptedToken.iv()));
            cipher.updateAAD(aad(memberId, encryptedToken.keyVersion()));
            byte[] plaintext = cipher.doFinal(encryptedToken.ciphertext());
            return new String(plaintext, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Apple credential을 복호화할 수 없습니다.", exception);
        }
    }

    private SecretKey resolveKey(String keyVersion) {
        validateKeyVersion(keyVersion);
        String encodedKey = parseKeyRing().get(keyVersion);
        if (isBlank(encodedKey)) {
            throw new IllegalStateException("Apple credential 암호화 키를 찾을 수 없습니다.");
        }

        final byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(encodedKey);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Apple credential 암호화 키 형식이 올바르지 않습니다.", exception);
        }
        if (keyBytes.length != AES_256_KEY_BYTES) {
            throw new IllegalStateException("Apple credential 암호화 키는 256-bit여야 합니다.");
        }
        return new SecretKeySpec(keyBytes, KEY_ALGORITHM);
    }

    private Map<String, String> parseKeyRing() {
        if (isBlank(configuredKeys)) {
            throw new IllegalStateException("Apple credential 암호화 설정이 누락되었습니다.");
        }

        Map<String, String> keyRing = new LinkedHashMap<>();
        for (String entry : configuredKeys.split(",", -1)) {
            int separator = entry.indexOf('=');
            if (separator <= 0) {
                throw new IllegalStateException("Apple credential 암호화 키 링 형식이 올바르지 않습니다.");
            }
            String version = entry.substring(0, separator).trim();
            String encodedKey = entry.substring(separator + 1).trim();
            validateKeyVersion(version);
            if (isBlank(encodedKey) || keyRing.putIfAbsent(version, encodedKey) != null) {
                throw new IllegalStateException("Apple credential 암호화 키 링 형식이 올바르지 않습니다.");
            }
        }
        return keyRing;
    }

    private void validateEncryptedInput(UUID memberId, EncryptedAppleRefreshToken encryptedToken) {
        if (memberId == null || encryptedToken == null
                || encryptedToken.iv().length != IV_BYTES
                || encryptedToken.ciphertext().length < TAG_BITS / Byte.SIZE) {
            throw new IllegalArgumentException("Apple credential 암호문이 올바르지 않습니다.");
        }
        validateKeyVersion(encryptedToken.keyVersion());
    }

    private void validateKeyVersion(String keyVersion) {
        if (isBlank(keyVersion) || !KEY_VERSION_PATTERN.matcher(keyVersion).matches()) {
            throw new IllegalStateException("Apple credential 암호화 키 버전이 올바르지 않습니다.");
        }
    }

    private byte[] aad(UUID memberId, String keyVersion) {
        return (AAD_CONTEXT + '\0' + memberId + '\0' + keyVersion).getBytes(StandardCharsets.UTF_8);
    }
}
