package com.recommendfood.batch.service;

import java.time.Instant;
import java.util.UUID;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.recommendfood.batch.config.AppleTokenRevocationProperties;
import com.recommendfood.batch.repository.AppleTokenRevocationRepository;

/** 실행 가능한 Apple token 철회 작업을 제한된 개수만큼 조정한다. */
@Service
public class AppleTokenRevocationService {
    private static final Logger log = LoggerFactory.getLogger(AppleTokenRevocationService.class);

    private final AppleTokenRevocationRepository repository;
    private final AppleTokenRevocationItemService itemService;
    private final AppleTokenRevocationProperties properties;
    private final AppleTokenRevocationMetrics metrics;

    /** 철회 작업 조회와 독립 처리 서비스를 연결한다. */
    public AppleTokenRevocationService(
            AppleTokenRevocationRepository repository,
            AppleTokenRevocationItemService itemService,
            AppleTokenRevocationProperties properties,
            AppleTokenRevocationMetrics metrics
    ) {
        this.repository = repository;
        this.itemService = itemService;
        this.properties = properties;
        this.metrics = metrics;
    }

    /**
     * 요청 시각까지 실행할 수 있는 철회 작업을 처리한다.
     *
     * @param requestedAt Job 시작 시각
     * @return 조회한 철회 작업 수
     * @throws IllegalStateException 하나 이상의 작업에서 예상하지 못한 실행 오류가 발생한 경우
     */
    public int processDueJobs(Instant requestedAt) {
        var jobIds = repository.findDueJobIds(requestedAt, properties.batchSize());
        BatchProcessingRecorder.observe(Map.of("selectedJobs", (long) jobIds.size()));
        int executionFailureCount = 0;
        for (UUID jobId : jobIds) {
            try {
                itemService.process(jobId);
            } catch (RuntimeException exception) {
                executionFailureCount++;
                BatchProcessingRecorder.observe(Map.of("executionErrors", 1L));
                metrics.executionFailure();
                log.error("Apple token 철회 작업 실행에 실패했습니다. jobId={}", jobId, exception);
            }
        }
        if (executionFailureCount > 0) {
            // 같은 실행의 나머지 작업을 처리한 뒤 Spring Batch 실행 실패로 노출
            throw new IllegalStateException(
                    "Apple token 철회 작업 실행 중 예상하지 못한 오류가 발생했습니다. failureCount="
                            + executionFailureCount
            );
        }
        log.info("Apple token 철회 Job을 완료했습니다. requestedJobCount={}", jobIds.size());
        return jobIds.size();
    }
}
