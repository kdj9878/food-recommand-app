package com.recommendfood.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AppleCredentialCipherTest {
    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String V1_KEY = encodedKey(1);
    private static final String V2_KEY = encodedKey(33);

    @DisplayName("refresh token을 AES-256-GCM으로 암호화하고 원문으로 복호화한다")
    @Test
    void encryptsAndDecryptsRefreshToken() {
        AppleCredentialCipher cipher = new AppleCredentialCipher("v1", "v1=" + V1_KEY);

        EncryptedAppleCredential encrypted = cipher.encrypt(MEMBER_ID, "apple-refresh-token");

        assertThat(encrypted.keyVersion()).isEqualTo("v1");
        assertThat(encrypted.iv()).hasSize(12);
        assertThat(encrypted.ciphertext())
                .hasSize("apple-refresh-token".getBytes(StandardCharsets.UTF_8).length + 16)
                .isNotEqualTo("apple-refresh-token".getBytes(StandardCharsets.UTF_8));
        assertThat(cipher.decrypt(MEMBER_ID, encrypted)).isEqualTo("apple-refresh-token");
    }

    @DisplayName("키 교체 뒤에도 키 링에 남은 이전 버전으로 복호화한다")
    @Test
    void decryptsPreviousKeyVersionAfterRotation() {
        EncryptedAppleCredential encrypted = cipher("v1", "v1=" + V1_KEY)
                .encrypt(MEMBER_ID, "apple-refresh-token");
        AppleCredentialCipher rotated = cipher("v2", "v1=" + V1_KEY + ",v2=" + V2_KEY);

        rotated.validateEncryptionConfiguration();
        rotated.validateDecryptionConfiguration();
        assertThat(rotated.decrypt(MEMBER_ID, encrypted)).isEqualTo("apple-refresh-token");
        assertThat(rotated.encrypt(MEMBER_ID, "new-token").keyVersion()).isEqualTo("v2");
    }

    @DisplayName("활성 키 버전이 키 링에 없으면 배포 설정을 거부한다")
    @Test
    void rejectsMissingActiveKeyVersion() {
        AppleCredentialCipher cipher = cipher("v2", "v1=" + V1_KEY);

        assertThatThrownBy(cipher::validateEncryptionConfiguration)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple credential 암호화 키를 찾을 수 없습니다.");
    }

    @DisplayName("복호화 전용 키 링도 모든 키의 AES-256 형식을 검증한다")
    @Test
    void rejectsMalformedInactiveKeyDuringDecryptionValidation() {
        AppleCredentialCipher cipher = cipher("", "v1=" + V1_KEY + ",v2=not-base64!");

        assertThatThrownBy(cipher::validateDecryptionConfiguration)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple credential 암호화 키 형식이 올바르지 않습니다.");
    }

    @DisplayName("회원 ID, 암호문, nonce 또는 키 버전 변경을 GCM 인증으로 거부한다")
    @Test
    void rejectsTamperedCredentialMaterial() {
        AppleCredentialCipher cipher = cipher("v1", "v1=" + V1_KEY + ",v2=" + V1_KEY);
        EncryptedAppleCredential encrypted = cipher.encrypt(MEMBER_ID, "apple-refresh-token");
        byte[] ciphertext = encrypted.ciphertext();
        ciphertext[0] ^= 1;

        assertThatThrownBy(() -> cipher.decrypt(UUID.randomUUID(), encrypted))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher.decrypt(MEMBER_ID, new EncryptedAppleCredential(
                ciphertext, encrypted.iv(), encrypted.keyVersion()
        ))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher.decrypt(MEMBER_ID, new EncryptedAppleCredential(
                encrypted.ciphertext(), encrypted.iv(), "v2"
        ))).isInstanceOf(IllegalStateException.class);
    }

    @DisplayName("잘못된 키 설정과 암호문 구조를 거부한다")
    @Test
    void rejectsInvalidConfigurationAndCiphertext() {
        assertThatThrownBy(() -> cipher("v1", "").encrypt(MEMBER_ID, "token"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher("v1", null).encrypt(MEMBER_ID, "token"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher("v1", "v1=not-base64!").encrypt(MEMBER_ID, "token"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher("v1", "v1=" + Base64.getEncoder().encodeToString(new byte[16]))
                .encrypt(MEMBER_ID, "token"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher("v1", "v1=" + V1_KEY).decrypt(
                MEMBER_ID,
                new EncryptedAppleCredential(new byte[16], new byte[8], "v1")
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @DisplayName("키 링의 구분자, 빈 키와 중복 버전을 거부한다")
    @Test
    void rejectsInvalidKeyRingStructure() {
        assertThatThrownBy(() -> cipher("v1", "v1").validateEncryptionConfiguration())
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher("v1", "=" + V1_KEY).validateEncryptionConfiguration())
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher("v1", "v1=").validateEncryptionConfiguration())
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher(
                "v1", "v1=" + V1_KEY + ",v1=" + V2_KEY
        ).validateEncryptionConfiguration()).isInstanceOf(IllegalStateException.class);
    }

    @DisplayName("복호화 입력의 회원, 암호문과 nonce 경계를 검증한다")
    @Test
    void rejectsInvalidEncryptedInput() {
        AppleCredentialCipher cipher = cipher("v1", "v1=" + V1_KEY);
        EncryptedAppleCredential valid = cipher.encrypt(MEMBER_ID, "token");

        assertThatThrownBy(() -> cipher.decrypt(null, valid))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cipher.decrypt(MEMBER_ID, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cipher.decrypt(MEMBER_ID, new EncryptedAppleCredential(
                new byte[15], new byte[12], "v1"
        ))).isInstanceOf(IllegalArgumentException.class);
    }

    @DisplayName("키 버전의 누락과 허용되지 않은 문자를 거부한다")
    @Test
    void rejectsInvalidKeyVersion() {
        assertThatThrownBy(() -> cipher(null, "v1=" + V1_KEY).validateEncryptionConfiguration())
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher(" ", "v1=" + V1_KEY).validateEncryptionConfiguration())
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher("v1!", "v1=" + V1_KEY).validateEncryptionConfiguration())
                .isInstanceOf(IllegalStateException.class);
    }

    @DisplayName("입력과 저장 용량 경계를 검증하고 반환 배열을 보호한다")
    @Test
    void validatesInputCapacityAndDefensiveCopies() {
        AppleCredentialCipher cipher = cipher("v1", "v1=" + V1_KEY);
        String maximumToken = "가".repeat(677) + "a";
        EncryptedAppleCredential encrypted = cipher.encrypt(MEMBER_ID, maximumToken);
        byte[] exposedCiphertext = encrypted.ciphertext();
        byte[] exposedIv = encrypted.iv();
        exposedCiphertext[0] ^= 1;
        exposedIv[0] ^= 1;

        assertThat(encrypted.ciphertext()).hasSize(2048);
        assertThat(cipher.decrypt(MEMBER_ID, encrypted)).isEqualTo(maximumToken);
        assertThatThrownBy(() -> cipher.encrypt(null, "token"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cipher.encrypt(MEMBER_ID, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cipher.encrypt(MEMBER_ID, " "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cipher.encrypt(MEMBER_ID, maximumToken + "a"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private AppleCredentialCipher cipher(String activeVersion, String keys) {
        return new AppleCredentialCipher(activeVersion, keys, new SecureRandom());
    }

    private static String encodedKey(int firstByte) {
        byte[] key = new byte[32];
        for (int index = 0; index < key.length; index++) {
            key[index] = (byte) (firstByte + index);
        }
        return Base64.getEncoder().encodeToString(key);
    }
}
