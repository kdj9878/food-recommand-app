package com.recommendfood.common.security;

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

/** Backend 저장과 Batch 철회가 공유하는 Apple credential AES-256-GCM 변환기. */
public final class AppleCredentialCipher {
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

    /**
     * 운영용 난수 생성기를 사용하는 암호화 변환기를 생성한다.
     *
     * @param activeKeyVersion 새 암호문에 기록할 키 버전
     * @param configuredKeys 쉼표로 구분한 {@code version=base64Key} 키 링
     */
    public AppleCredentialCipher(String activeKeyVersion, String configuredKeys) {
        this(activeKeyVersion, configuredKeys, new SecureRandom());
    }

    /**
     * 지정한 난수 생성기를 사용하는 암호화 변환기를 생성한다.
     *
     * @param activeKeyVersion 새 암호문에 기록할 키 버전
     * @param configuredKeys 쉼표로 구분한 {@code version=base64Key} 키 링
     * @param secureRandom GCM nonce 생성기
     */
    public AppleCredentialCipher(
            String activeKeyVersion,
            String configuredKeys,
            SecureRandom secureRandom
    ) {
        this.activeKeyVersion = activeKeyVersion;
        this.configuredKeys = configuredKeys;
        this.secureRandom = secureRandom;
    }

    /**
     * 새 credential 저장에 사용할 활성 키와 키 링 전체 형식을 검증한다.
     *
     * @throws IllegalStateException 활성 버전이 키 링에 없거나 키 형식이 올바르지 않은 경우
     */
    public void validateEncryptionConfiguration() {
        Map<String, String> keyRing = parseKeyRing();
        resolveKey(activeKeyVersion, keyRing);
        keyRing.values().forEach(this::decodeKey);
    }

    /**
     * 저장된 credential 복호화에 사용할 키 링 전체 형식을 검증한다.
     *
     * @throws IllegalStateException 키 링이 비어 있거나 키 형식이 올바르지 않은 경우
     */
    public void validateDecryptionConfiguration() {
        parseKeyRing().values().forEach(this::decodeKey);
    }

    /**
     * Apple refresh token을 활성 키로 암호화한다.
     *
     * @param memberId credential 소유 회원 ID
     * @param refreshToken Apple refresh token 원문
     * @return 암호문, nonce와 키 버전
     */
    public EncryptedAppleCredential encrypt(UUID memberId, String refreshToken) {
        if (memberId == null || refreshToken == null || refreshToken.isBlank()) {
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
            return new EncryptedAppleCredential(cipher.doFinal(plaintext), iv, activeKeyVersion);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Apple credential을 암호화할 수 없습니다.", exception);
        }
    }

    /**
     * 저장된 Apple refresh token을 레코드의 키 버전으로 복호화한다.
     *
     * @param memberId credential 소유 회원 ID
     * @param encryptedCredential DB에서 조회한 암호화 자료
     * @return Apple refresh token 원문
     */
    public String decrypt(UUID memberId, EncryptedAppleCredential encryptedCredential) {
        validateEncryptedInput(memberId, encryptedCredential);
        SecretKey key = resolveKey(encryptedCredential.keyVersion());

        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, encryptedCredential.iv()));
            cipher.updateAAD(aad(memberId, encryptedCredential.keyVersion()));
            return new String(cipher.doFinal(encryptedCredential.ciphertext()), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Apple credential을 복호화할 수 없습니다.", exception);
        }
    }

    private SecretKey resolveKey(String keyVersion) {
        return resolveKey(keyVersion, parseKeyRing());
    }

    private SecretKey resolveKey(String keyVersion, Map<String, String> keyRing) {
        validateKeyVersion(keyVersion);
        String encodedKey = keyRing.get(keyVersion);
        if (encodedKey == null) {
            throw new IllegalStateException("Apple credential 암호화 키를 찾을 수 없습니다.");
        }

        return decodeKey(encodedKey);
    }

    private SecretKey decodeKey(String encodedKey) {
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
        if (configuredKeys == null || configuredKeys.isBlank()) {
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
            if (encodedKey.isBlank() || keyRing.putIfAbsent(version, encodedKey) != null) {
                throw new IllegalStateException("Apple credential 암호화 키 링 형식이 올바르지 않습니다.");
            }
        }
        return keyRing;
    }

    private void validateEncryptedInput(
            UUID memberId,
            EncryptedAppleCredential encryptedCredential
    ) {
        if (memberId == null || encryptedCredential == null
                || encryptedCredential.iv().length != IV_BYTES
                || encryptedCredential.ciphertext().length < TAG_BITS / Byte.SIZE) {
            throw new IllegalArgumentException("Apple credential 암호문이 올바르지 않습니다.");
        }
        validateKeyVersion(encryptedCredential.keyVersion());
    }

    private void validateKeyVersion(String keyVersion) {
        if (keyVersion == null || keyVersion.isBlank()
                || !KEY_VERSION_PATTERN.matcher(keyVersion).matches()) {
            throw new IllegalStateException("Apple credential 암호화 키 버전이 올바르지 않습니다.");
        }
    }

    private byte[] aad(UUID memberId, String keyVersion) {
        return (AAD_CONTEXT + '\0' + memberId + '\0' + keyVersion)
                .getBytes(StandardCharsets.UTF_8);
    }
}
