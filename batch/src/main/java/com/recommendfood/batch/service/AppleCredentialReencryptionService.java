package com.recommendfood.batch.service;

import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.recommendfood.batch.config.AppleCredentialReencryptionProperties;
import com.recommendfood.batch.repository.AppleCredentialReencryptionRepository;

/** 활성 키가 아닌 Apple credential을 제한된 개수만큼 재암호화한다. */
@Service
public class AppleCredentialReencryptionService {
    private static final Logger log = LoggerFactory.getLogger(
            AppleCredentialReencryptionService.class
    );

    private final AppleCredentialReencryptionRepository repository;
    private final AppleCredentialReencryptionItemService itemService;
    private final AppleCredentialReencryptionProperties properties;

    /** 재암호화 대상 조회와 독립 행 처리 서비스를 연결한다. */
    public AppleCredentialReencryptionService(
            AppleCredentialReencryptionRepository repository,
            AppleCredentialReencryptionItemService itemService,
            AppleCredentialReencryptionProperties properties
    ) {
        this.repository = repository;
        this.itemService = itemService;
        this.properties = properties;
    }

    /**
     * 활성 키가 아닌 credential을 실행당 처리 한도까지 재암호화한다.
     *
     * @param requestedAt Job 요청 시각
     * @return 실제 재암호화한 credential 수
     * @throws IllegalStateException 하나 이상의 credential 처리에 실패한 경우
     */
    public int reencrypt(Instant requestedAt) {
        var memberIds = repository.findCandidateMemberIds(
                properties.activeKeyVersion(),
                properties.batchSize()
        );
        int updatedCount = 0;
        int failureCount = 0;
        for (UUID memberId : memberIds) {
            try {
                if (itemService.process(memberId, requestedAt)) {
                    updatedCount++;
                }
            } catch (RuntimeException exception) {
                failureCount++;
                log.error("Apple credential 재암호화에 실패했습니다. memberId={}", memberId, exception);
            }
        }
        if (failureCount > 0) {
            // 정상 행을 계속 처리한 뒤 실패 실행을 운영에 노출
            throw new IllegalStateException(
                    "Apple credential 재암호화 중 오류가 발생했습니다. failureCount="
                            + failureCount
            );
        }
        log.info(
                "Apple credential 재암호화 Job을 완료했습니다. candidateCount={}, updatedCount={}",
                memberIds.size(),
                updatedCount
        );
        return updatedCount;
    }
}
