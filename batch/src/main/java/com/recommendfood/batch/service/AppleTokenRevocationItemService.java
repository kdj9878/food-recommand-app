package com.recommendfood.batch.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.batch.client.AppleTokenRevocationClient;
import com.recommendfood.batch.client.AppleTokenRevocationException;
import com.recommendfood.batch.client.AppleTokenRevocationFailureType;
import com.recommendfood.batch.config.AppleTokenRevocationProperties;
import com.recommendfood.batch.records.AppleTokenRevocationTask;
import com.recommendfood.batch.repository.AppleTokenRevocationRepository;
import com.recommendfood.common.security.AppleCredentialCipher;
import com.recommendfood.common.security.EncryptedAppleCredential;

/** Apple token 철회 outbox 한 건을 독립 트랜잭션으로 처리한다. */
@Service
public class AppleTokenRevocationItemService {
    private static final Logger log = LoggerFactory.getLogger(
            AppleTokenRevocationItemService.class
    );

    private final AppleTokenRevocationRepository repository;
    private final AppleTokenRevocationClient client;
    private final AppleTokenRevocationProperties properties;
    private final AppleTokenRevocationMetrics metrics;
    private final Clock clock;

    /** 운영 UTC 시계를 사용하는 작업 처리기를 생성한다. */
    @Autowired
    public AppleTokenRevocationItemService(
            AppleTokenRevocationRepository repository,
            AppleTokenRevocationClient client,
            AppleTokenRevocationProperties properties,
            AppleTokenRevocationMetrics metrics
    ) {
        this(repository, client, properties, metrics, Clock.systemUTC());
    }

    AppleTokenRevocationItemService(
            AppleTokenRevocationRepository repository,
            AppleTokenRevocationClient client,
            AppleTokenRevocationProperties properties,
            AppleTokenRevocationMetrics metrics,
            Clock clock
    ) {
        this.repository = repository;
        this.client = client;
        this.properties = properties;
        this.metrics = metrics;
        this.clock = clock;
    }

    /**
     * 작업을 잠그고 Apple 철회 결과를 반영한다.
     *
     * @param jobId 철회 작업 ID
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void process(UUID jobId) {
        AppleTokenRevocationTask task = repository.findByIdForUpdate(jobId).orElse(null);
        Instant attemptedAt = clock.instant();
        if (task == null || !"PENDING".equals(task.status())
                || task.nextAttemptAt() == null || task.nextAttemptAt().isAfter(attemptedAt)) {
            BatchProcessingRecorder.add(Map.of("excluded", 1L));
            return;
        }

        final String refreshToken;
        try {
            refreshToken = new AppleCredentialCipher("", properties.encryptionKeys())
                    .decrypt(task.memberId(), encryptedCredential(task));
        } catch (IllegalStateException | IllegalArgumentException exception) {
            recordFailure(
                    task,
                    attemptedAt,
                    AppleTokenRevocationFailureType.CREDENTIAL_DECRYPTION
            );
            return;
        }

        try {
            client.revoke(refreshToken);
            repository.deleteById(task.id());
            BatchProcessingRecorder.add(Map.of("succeeded", 1L));
            metrics.success();
        } catch (AppleTokenRevocationException exception) {
            recordFailure(task, attemptedAt, exception.failureType());
        }
    }

    private EncryptedAppleCredential encryptedCredential(AppleTokenRevocationTask task) {
        return new EncryptedAppleCredential(
                task.ciphertext(),
                task.iv(),
                task.keyVersion()
        );
    }

    private void recordFailure(
            AppleTokenRevocationTask task,
            Instant attemptedAt,
            AppleTokenRevocationFailureType failureType
    ) {
        int completedAttempts = task.attemptCount() + 1;
        if (completedAttempts >= properties.maxAttempts()) {
            repository.recordFailure(
                    task.id(), completedAttempts, "EXHAUSTED", attemptedAt, null
            );
            BatchProcessingRecorder.add(Map.of("exhausted", 1L));
            metrics.exhausted();
            log.error(
                    "Apple token 철회 재시도를 소진했습니다. jobId={}, attempts={}, failureType={}",
                    task.id(),
                    completedAttempts,
                    failureType.logValue()
            );
            return;
        }

        Instant nextAttemptAt = attemptedAt.plus(properties.retryDelay(completedAttempts));
        repository.recordFailure(
                task.id(), completedAttempts, "PENDING", attemptedAt, nextAttemptAt
        );
        BatchProcessingRecorder.add(Map.of("retryScheduled", 1L));
        metrics.retry();
        log.warn(
                "Apple token 철회를 재시도합니다. jobId={}, attempt={}, nextAttemptAt={}, failureType={}",
                task.id(),
                completedAttempts,
                nextAttemptAt,
                failureType.logValue()
        );
    }
}
