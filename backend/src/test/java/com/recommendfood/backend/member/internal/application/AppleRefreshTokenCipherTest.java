package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AppleRefreshTokenCipherTest {
    private static final UUID MEMBER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String V1_KEY = encodedKey(1);
    private static final String V2_KEY = encodedKey(33);

    @DisplayName("refresh token을 AES-256-GCM으로 암호화하고 원문으로 복호화한다")
    @Test
    void encryptsAndDecryptsRefreshToken() {
        AppleRefreshTokenCipher cipher = cipher("v1", "v1=" + V1_KEY);

        EncryptedAppleRefreshToken encrypted = cipher.encrypt(MEMBER_ID, "apple-refresh-token");

        assertThat(encrypted.keyVersion()).isEqualTo("v1");
        assertThat(encrypted.iv()).hasSize(12);
        assertThat(encrypted.ciphertext())
                .hasSize("apple-refresh-token".getBytes(StandardCharsets.UTF_8).length + 16)
                .isNotEqualTo("apple-refresh-token".getBytes(StandardCharsets.UTF_8));
        assertThat(cipher.decrypt(MEMBER_ID, encrypted)).isEqualTo("apple-refresh-token");
    }

    @DisplayName("같은 refresh token도 암호화할 때마다 서로 다른 nonce와 암호문을 생성한다")
    @Test
    void generatesFreshNonceForEveryEncryption() {
        AppleRefreshTokenCipher cipher = cipher("v1", "v1=" + V1_KEY);

        EncryptedAppleRefreshToken first = cipher.encrypt(MEMBER_ID, "same-token");
        EncryptedAppleRefreshToken second = cipher.encrypt(MEMBER_ID, "same-token");

        assertThat(first.iv()).isNotEqualTo(second.iv());
        assertThat(first.ciphertext()).isNotEqualTo(second.ciphertext());
    }

    @DisplayName("키 교체 후에도 키 링에 남은 이전 버전으로 기존 암호문을 복호화한다")
    @Test
    void decryptsPreviousKeyVersionAfterRotation() {
        EncryptedAppleRefreshToken encrypted = cipher("v1", "v1=" + V1_KEY)
                .encrypt(MEMBER_ID, "apple-refresh-token");
        AppleRefreshTokenCipher rotatedCipher = cipher("v2", "v1=" + V1_KEY + ",v2=" + V2_KEY);

        assertThat(rotatedCipher.decrypt(MEMBER_ID, encrypted)).isEqualTo("apple-refresh-token");
        assertThat(rotatedCipher.encrypt(MEMBER_ID, "new-token").keyVersion()).isEqualTo("v2");
    }

    @DisplayName("암호문을 다른 회원 credential로 옮기면 GCM 인증에 실패한다")
    @Test
    void rejectsCiphertextBoundToAnotherMember() {
        AppleRefreshTokenCipher cipher = cipher("v1", "v1=" + V1_KEY);
        EncryptedAppleRefreshToken encrypted = cipher.encrypt(MEMBER_ID, "apple-refresh-token");

        assertThatThrownBy(() -> cipher.decrypt(UUID.randomUUID(), encrypted))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple credential을 복호화할 수 없습니다.");
    }

    @DisplayName("암호문이 변경되면 GCM 인증에 실패한다")
    @Test
    void rejectsTamperedCiphertext() {
        AppleRefreshTokenCipher cipher = cipher("v1", "v1=" + V1_KEY);
        EncryptedAppleRefreshToken encrypted = cipher.encrypt(MEMBER_ID, "apple-refresh-token");
        byte[] tampered = encrypted.ciphertext();
        tampered[0] ^= 1;
        EncryptedAppleRefreshToken changed = new EncryptedAppleRefreshToken(
                tampered,
                encrypted.iv(),
                encrypted.keyVersion()
        );

        assertThatThrownBy(() -> cipher.decrypt(MEMBER_ID, changed))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple credential을 복호화할 수 없습니다.");
    }

    @DisplayName("같은 키를 사용해도 키 버전을 바꾸면 GCM 인증에 실패한다")
    @Test
    void rejectsTamperedKeyVersionEvenWithSameKey() {
        AppleRefreshTokenCipher cipher = cipher("v1", "v1=" + V1_KEY + ",v2=" + V1_KEY);
        EncryptedAppleRefreshToken encrypted = cipher.encrypt(MEMBER_ID, "apple-refresh-token");
        EncryptedAppleRefreshToken changed = new EncryptedAppleRefreshToken(
                encrypted.ciphertext(), encrypted.iv(), "v2"
        );

        assertThatThrownBy(() -> cipher.decrypt(MEMBER_ID, changed))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple credential을 복호화할 수 없습니다.");
    }

    @DisplayName("nonce가 변경되면 GCM 인증에 실패한다")
    @Test
    void rejectsTamperedNonce() {
        AppleRefreshTokenCipher cipher = cipher("v1", "v1=" + V1_KEY);
        EncryptedAppleRefreshToken encrypted = cipher.encrypt(MEMBER_ID, "apple-refresh-token");
        byte[] changedIv = encrypted.iv();
        changedIv[0] ^= 1;
        EncryptedAppleRefreshToken changed = new EncryptedAppleRefreshToken(
                encrypted.ciphertext(), changedIv, encrypted.keyVersion()
        );

        assertThatThrownBy(() -> cipher.decrypt(MEMBER_ID, changed))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple credential을 복호화할 수 없습니다.");
    }

    @DisplayName("키 링에 없는 버전의 암호문은 복호화하지 않는다")
    @Test
    void rejectsUnknownKeyVersion() {
        AppleRefreshTokenCipher cipher = cipher("v1", "v1=" + V1_KEY);
        EncryptedAppleRefreshToken encrypted = new EncryptedAppleRefreshToken(
                new byte[16],
                new byte[12],
                "retired"
        );

        assertThatThrownBy(() -> cipher.decrypt(MEMBER_ID, encrypted))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple credential 암호화 키를 찾을 수 없습니다.");
    }

    @DisplayName("Base64 디코딩 결과가 256-bit가 아닌 키는 거부한다")
    @Test
    void rejectsNonAes256Key() {
        String shortKey = Base64.getEncoder().encodeToString(new byte[16]);
        AppleRefreshTokenCipher cipher = cipher("v1", "v1=" + shortKey);

        assertThatThrownBy(() -> cipher.encrypt(MEMBER_ID, "apple-refresh-token"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple credential 암호화 키는 256-bit여야 합니다.");
    }

    @DisplayName("Base64가 아닌 키 설정은 거부한다")
    @Test
    void rejectsMalformedBase64Key() {
        AppleRefreshTokenCipher cipher = cipher("v1", "v1=not-base64!");

        assertThatThrownBy(() -> cipher.encrypt(MEMBER_ID, "apple-refresh-token"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple credential 암호화 키 형식이 올바르지 않습니다.");
    }

    @DisplayName("암호화 키 설정이 누락되면 token을 처리하지 않는다")
    @Test
    void rejectsMissingKeyRing() {
        AppleRefreshTokenCipher cipher = new AppleRefreshTokenCipher(
                new AppleCredentialEncryptionProperties("v1", "")
        );

        assertThatThrownBy(() -> cipher.encrypt(MEMBER_ID, "apple-refresh-token"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple credential 암호화 설정이 누락되었습니다.");
    }

    @DisplayName("중복 버전이 있는 키 링은 거부한다")
    @Test
    void rejectsDuplicateKeyVersion() {
        AppleRefreshTokenCipher cipher = cipher("v1", "v1=" + V1_KEY + ",v1=" + V2_KEY);

        assertThatThrownBy(() -> cipher.encrypt(MEMBER_ID, "apple-refresh-token"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple credential 암호화 키 링 형식이 올바르지 않습니다.");
    }

    @DisplayName("빈 refresh token은 암호화하지 않는다")
    @Test
    void rejectsBlankRefreshToken() {
        AppleRefreshTokenCipher cipher = cipher("v1", "v1=" + V1_KEY);

        assertThatThrownBy(() -> cipher.encrypt(MEMBER_ID, " "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Apple credential 암호화 입력이 올바르지 않습니다.");
    }

    @DisplayName("암호문 컬럼 용량을 넘는 refresh token은 암호화하지 않는다")
    @Test
    void rejectsRefreshTokenLargerThanStorageCapacity() {
        AppleRefreshTokenCipher cipher = cipher("v1", "v1=" + V1_KEY);

        assertThatThrownBy(() -> cipher.encrypt(MEMBER_ID, "a".repeat(2033)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Apple refresh token이 저장 가능한 길이를 초과했습니다.");
    }

    @DisplayName("저장 용량 경계는 문자 수가 아닌 UTF-8 바이트 길이로 검증한다")
    @Test
    void validatesUtf8StorageCapacityIncludingAuthenticationTag() {
        AppleRefreshTokenCipher cipher = cipher("v1", "v1=" + V1_KEY);
        String maximumToken = "가".repeat(677) + "a";

        EncryptedAppleRefreshToken encrypted = cipher.encrypt(MEMBER_ID, maximumToken);

        assertThat(encrypted.ciphertext()).hasSize(2048);
        assertThat(cipher.decrypt(MEMBER_ID, encrypted)).isEqualTo(maximumToken);
        assertThatThrownBy(() -> cipher.encrypt(MEMBER_ID, maximumToken + "a"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Apple refresh token이 저장 가능한 길이를 초과했습니다.");
    }

    @DisplayName("96-bit가 아닌 nonce를 가진 암호문은 복호화하지 않는다")
    @Test
    void rejectsInvalidNonceLength() {
        AppleRefreshTokenCipher cipher = cipher("v1", "v1=" + V1_KEY);
        EncryptedAppleRefreshToken encrypted = new EncryptedAppleRefreshToken(
                new byte[16],
                new byte[8],
                "v1"
        );

        assertThatThrownBy(() -> cipher.decrypt(MEMBER_ID, encrypted))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Apple credential 암호문이 올바르지 않습니다.");
    }

    @DisplayName("암호화 결과의 byte 배열은 외부 변경으로부터 보호한다")
    @Test
    void protectsEncryptedBytesFromMutation() {
        AppleRefreshTokenCipher cipher = cipher("v1", "v1=" + V1_KEY);
        EncryptedAppleRefreshToken encrypted = cipher.encrypt(MEMBER_ID, "apple-refresh-token");
        byte[] exposedCiphertext = encrypted.ciphertext();
        byte[] exposedIv = encrypted.iv();

        exposedCiphertext[0] ^= 1;
        exposedIv[0] ^= 1;

        assertThat(cipher.decrypt(MEMBER_ID, encrypted)).isEqualTo("apple-refresh-token");
    }

    private AppleRefreshTokenCipher cipher(String activeVersion, String keys) {
        return new AppleRefreshTokenCipher(
                new AppleCredentialEncryptionProperties(activeVersion, keys),
                new SecureRandom()
        );
    }

    private static String encodedKey(int firstByte) {
        byte[] key = new byte[32];
        for (int index = 0; index < key.length; index++) {
            key[index] = (byte) (firstByte + index);
        }
        return Base64.getEncoder().encodeToString(key);
    }
}
