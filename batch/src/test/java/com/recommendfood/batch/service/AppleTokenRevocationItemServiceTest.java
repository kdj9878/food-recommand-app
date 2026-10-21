package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.recommendfood.batch.client.AppleTokenRevocationClient;
import com.recommendfood.batch.client.AppleTokenRevocationException;
import com.recommendfood.batch.client.AppleTokenRevocationFailureType;
import com.recommendfood.batch.config.AppleTokenRevocationProperties;
import com.recommendfood.batch.records.AppleTokenRevocationTask;
import com.recommendfood.batch.repository.AppleTokenRevocationRepository;
import com.recommendfood.common.security.AppleCredentialCipher;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class AppleTokenRevocationItemServiceTest {
    private static final Instant NOW = Instant.parse("2026-10-20T00:00:00Z");
    private static final UUID JOB_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID MEMBER_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final String ENCODED_KEY = Base64.getEncoder().encodeToString(new byte[32]);

    @Mock AppleTokenRevocationRepository repository;
    @Mock AppleTokenRevocationClient client;
    @Mock AppleTokenRevocationMetrics metrics;

    private AppleTokenRevocationItemService service;

    @BeforeEach
    void setUp() {
        service = service(3);
    }

    @DisplayName("Apple API 철회가 성공하면 암호문을 포함한 작업을 삭제한다")
    @Test
    void deletesSuccessfulJob() {
        given(repository.findByIdForUpdate(JOB_ID)).willReturn(Optional.of(task(0, NOW)));

        service.process(JOB_ID);

        verify(client).revoke("apple-refresh-token");
        verify(repository).deleteById(JOB_ID);
        verify(metrics).success();
    }

    @DisplayName("Apple API 장애는 지수 backoff 다음 실행 시각을 기록한다")
    @Test
    void schedulesRetry(CapturedOutput output) {
        given(repository.findByIdForUpdate(JOB_ID)).willReturn(Optional.of(task(0, NOW)));
        willThrow(new AppleTokenRevocationException(
                AppleTokenRevocationFailureType.APPLE_API_RESPONSE,
                "Apple 장애",
                null
        ))
                .given(client).revoke("apple-refresh-token");

        service.process(JOB_ID);

        verify(repository).recordFailure(
                JOB_ID,
                1,
                "PENDING",
                NOW,
                NOW.plus(Duration.ofMinutes(1))
        );
        verify(repository, never()).deleteById(any());
        verify(metrics).retry();
        assertThat(output).contains("failureType=apple_api_response");
        assertThat(output).doesNotContain("apple-refresh-token");
    }

    @DisplayName("최대 시도 횟수를 소진하면 작업을 보존하고 소진 상태로 전환한다")
    @Test
    void exhaustsRetries() {
        service = service(1);
        given(repository.findByIdForUpdate(JOB_ID)).willReturn(Optional.of(task(0, NOW)));
        willThrow(new AppleTokenRevocationException(
                AppleTokenRevocationFailureType.APPLE_API_CONNECTION,
                "Apple 장애",
                null
        ))
                .given(client).revoke("apple-refresh-token");

        service.process(JOB_ID);

        verify(repository).recordFailure(JOB_ID, 1, "EXHAUSTED", NOW, null);
        verify(metrics).exhausted();
    }

    @DisplayName("credential 복호화 실패는 원인을 분류하고 Apple API를 호출하지 않는다")
    @Test
    void classifiesCredentialDecryptionFailure(CapturedOutput output) {
        given(repository.findByIdForUpdate(JOB_ID))
                .willReturn(Optional.of(task(0, NOW, "retired")));

        service.process(JOB_ID);

        verify(client, never()).revoke(any());
        verify(repository).recordFailure(
                JOB_ID,
                1,
                "PENDING",
                NOW,
                NOW.plus(Duration.ofMinutes(1))
        );
        assertThat(output).contains("failureType=credential_decryption");
    }

    @DisplayName("다음 실행 시각 전인 작업은 Apple API를 호출하지 않는다")
    @Test
    void skipsJobBeforeNextAttempt() {
        given(repository.findByIdForUpdate(JOB_ID))
                .willReturn(Optional.of(task(0, NOW.plusSeconds(1))));

        service.process(JOB_ID);

        verify(client, never()).revoke(any());
        verify(repository, never()).deleteById(any());
    }

    @DisplayName("삭제되었거나 다른 실행자가 처리한 작업은 건너뛴다")
    @Test
    void skipsMissingJob() {
        given(repository.findByIdForUpdate(JOB_ID)).willReturn(Optional.empty());

        service.process(JOB_ID);

        verify(client, never()).revoke(any());
        verify(repository, never()).deleteById(any());
    }

    @DisplayName("대기 상태가 아닌 작업은 건너뛴다")
    @Test
    void skipsNonPendingJob() {
        given(repository.findByIdForUpdate(JOB_ID))
                .willReturn(Optional.of(task(0, NOW, "v1", "EXHAUSTED")));

        service.process(JOB_ID);

        verify(client, never()).revoke(any());
        verify(repository, never()).deleteById(any());
    }

    @DisplayName("다음 실행 시각이 없는 작업은 건너뛴다")
    @Test
    void skipsJobWithoutNextAttempt() {
        given(repository.findByIdForUpdate(JOB_ID))
                .willReturn(Optional.of(task(0, null)));

        service.process(JOB_ID);

        verify(client, never()).revoke(any());
        verify(repository, never()).deleteById(any());
    }

    private AppleTokenRevocationItemService service(int maxAttempts) {
        return new AppleTokenRevocationItemService(
                repository,
                client,
                properties(maxAttempts),
                metrics,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    private AppleTokenRevocationTask task(int attemptCount, Instant nextAttemptAt) {
        return task(attemptCount, nextAttemptAt, "v1");
    }

    private AppleTokenRevocationTask task(
            int attemptCount,
            Instant nextAttemptAt,
            String keyVersion
    ) {
        return task(attemptCount, nextAttemptAt, keyVersion, "PENDING");
    }

    private AppleTokenRevocationTask task(
            int attemptCount,
            Instant nextAttemptAt,
            String keyVersion,
            String status
    ) {
        var encrypted = new AppleCredentialCipher("v1", "v1=" + ENCODED_KEY)
                .encrypt(MEMBER_ID, "apple-refresh-token");
        assertThat(encrypted.keyVersion()).isEqualTo("v1");
        return new AppleTokenRevocationTask(
                JOB_ID,
                MEMBER_ID,
                encrypted.ciphertext(),
                encrypted.iv(),
                keyVersion,
                status,
                attemptCount,
                nextAttemptAt
        );
    }

    private AppleTokenRevocationProperties properties(int maxAttempts) {
        return new AppleTokenRevocationProperties(
                true,
                "0 * * * * *",
                20,
                maxAttempts,
                Duration.ofMinutes(1),
                Duration.ofHours(6),
                "xyz.meochuri.app",
                "team-id",
                "key-id",
                "private-key",
                "v1=" + ENCODED_KEY
        );
    }
}
