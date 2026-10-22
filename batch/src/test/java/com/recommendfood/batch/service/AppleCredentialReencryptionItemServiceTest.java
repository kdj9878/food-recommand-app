package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.batch.config.AppleCredentialReencryptionProperties;
import com.recommendfood.batch.records.AppleCredentialReencryptionTask;
import com.recommendfood.batch.repository.AppleCredentialReencryptionRepository;
import com.recommendfood.common.security.AppleCredentialCipher;
import com.recommendfood.common.security.EncryptedAppleCredential;

@ExtendWith(MockitoExtension.class)
class AppleCredentialReencryptionItemServiceTest {
    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant NOW = Instant.parse("2026-10-22T00:00:00Z");
    private static final String V1_KEY = Base64.getEncoder().encodeToString(new byte[32]);
    private static final String V2_KEY = Base64.getEncoder().encodeToString(filledKey());
    private static final String KEY_RING = "v1=" + V1_KEY + ",v2=" + V2_KEY;

    @Mock AppleCredentialReencryptionRepository repository;

    private AppleCredentialReencryptionItemService service;

    @BeforeEach
    void setUp() {
        service = new AppleCredentialReencryptionItemService(
                repository,
                properties()
        );
    }

    @DisplayName("이전 키 credential을 복호화해 활성 키와 새 IV로 갱신한다")
    @Test
    void reencryptsWithActiveKey() {
        EncryptedAppleCredential oldCredential = new AppleCredentialCipher("v1", KEY_RING)
                .encrypt(MEMBER_ID, "apple-refresh-token");
        given(repository.findByMemberIdForUpdate(MEMBER_ID)).willReturn(Optional.of(
                new AppleCredentialReencryptionTask(MEMBER_ID, oldCredential)
        ));
        given(repository.updateCredential(
                eq(MEMBER_ID), eq("v1"), org.mockito.ArgumentMatchers.any(), eq(NOW)
        )).willReturn(1);
        ArgumentCaptor<EncryptedAppleCredential> credentialCaptor =
                ArgumentCaptor.forClass(EncryptedAppleCredential.class);

        assertThat(service.process(MEMBER_ID, NOW)).isTrue();

        verify(repository).updateCredential(
                eq(MEMBER_ID), eq("v1"), credentialCaptor.capture(), eq(NOW)
        );
        EncryptedAppleCredential updated = credentialCaptor.getValue();
        assertThat(updated.keyVersion()).isEqualTo("v2");
        assertThat(updated.iv()).isNotEqualTo(oldCredential.iv());
        assertThat(new AppleCredentialCipher("v2", KEY_RING).decrypt(MEMBER_ID, updated))
                .isEqualTo("apple-refresh-token");
    }

    @DisplayName("삭제되었거나 이미 활성 키인 credential은 갱신하지 않는다")
    @Test
    void skipsMissingOrAlreadyActiveCredential() {
        given(repository.findByMemberIdForUpdate(MEMBER_ID)).willReturn(Optional.empty());
        assertThat(service.process(MEMBER_ID, NOW)).isFalse();

        EncryptedAppleCredential active = new AppleCredentialCipher("v2", KEY_RING)
                .encrypt(MEMBER_ID, "token");
        given(repository.findByMemberIdForUpdate(MEMBER_ID)).willReturn(Optional.of(
                new AppleCredentialReencryptionTask(MEMBER_ID, active)
        ));
        assertThat(service.process(MEMBER_ID, NOW)).isFalse();

        verify(repository, never()).updateCredential(
                eq(MEMBER_ID),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(),
                eq(NOW)
        );
    }

    @DisplayName("잠근 credential 갱신 건수가 1이 아니면 실패한다")
    @Test
    void rejectsMissingUpdate() {
        EncryptedAppleCredential oldCredential = new AppleCredentialCipher("v1", KEY_RING)
                .encrypt(MEMBER_ID, "token");
        given(repository.findByMemberIdForUpdate(MEMBER_ID)).willReturn(Optional.of(
                new AppleCredentialReencryptionTask(MEMBER_ID, oldCredential)
        ));

        assertThatThrownBy(() -> service.process(MEMBER_ID, NOW))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple credential 재암호화 갱신에 실패했습니다.");
    }

    @DisplayName("재암호화 작업 입력은 필수 값을 검증한다")
    @Test
    void validatesTaskInput() {
        EncryptedAppleCredential credential = new AppleCredentialCipher("v1", KEY_RING)
                .encrypt(MEMBER_ID, "token");

        assertThatThrownBy(() -> new AppleCredentialReencryptionTask(null, credential))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new AppleCredentialReencryptionTask(MEMBER_ID, null))
                .isInstanceOf(NullPointerException.class);
    }

    private AppleCredentialReencryptionProperties properties() {
        return new AppleCredentialReencryptionProperties(
                true, "0 */5 * * * *", 100, "v2", KEY_RING
        );
    }

    private static byte[] filledKey() {
        byte[] key = new byte[32];
        java.util.Arrays.fill(key, (byte) 1);
        return key;
    }
}
