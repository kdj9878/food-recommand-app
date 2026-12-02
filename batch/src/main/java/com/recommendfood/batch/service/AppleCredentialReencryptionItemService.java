package com.recommendfood.batch.service;

import java.time.Instant;
import java.util.UUID;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.batch.config.AppleCredentialReencryptionProperties;
import com.recommendfood.batch.repository.AppleCredentialReencryptionRepository;
import com.recommendfood.common.security.AppleCredentialCipher;

/** 회원별 Apple credential을 독립 트랜잭션으로 재암호화한다. */
@Service
public class AppleCredentialReencryptionItemService {
    private final AppleCredentialReencryptionRepository repository;
    private final AppleCredentialReencryptionProperties properties;
    private final AppleCredentialCipher cipher;

    /** 재암호화 저장소와 키 설정을 연결한다. */
    public AppleCredentialReencryptionItemService(
            AppleCredentialReencryptionRepository repository,
            AppleCredentialReencryptionProperties properties
    ) {
        this.repository = repository;
        this.properties = properties;
        this.cipher = new AppleCredentialCipher(
                properties.activeKeyVersion(),
                properties.encryptionKeys()
        );
    }

    /**
     * 회원 credential을 잠근 뒤 현재 활성 키로 다시 암호화한다.
     *
     * @param memberId 재암호화 대상 회원
     * @param requestedAt Job 요청 시각
     * @return 실제 암호문을 갱신했으면 {@code true}
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean process(UUID memberId, Instant requestedAt) {
        var task = repository.findByMemberIdForUpdate(memberId).orElse(null);
        if (task == null
                || properties.activeKeyVersion().equals(task.credential().keyVersion())) {
            // 로그인 갱신이나 탈퇴가 먼저 완료된 행은 중복 처리하지 않음
            return false;
        }

        String refreshToken = cipher.decrypt(memberId, task.credential());
        var encrypted = cipher.encrypt(memberId, refreshToken);
        int updated = repository.updateCredential(
                memberId,
                task.credential().keyVersion(),
                encrypted,
                requestedAt
        );
        if (updated != 1) {
            throw new IllegalStateException("Apple credential 재암호화 갱신에 실패했습니다.");
        }
        BatchProcessingRecorder.add(Map.of("reencryptedCredentials", 1L));
        return true;
    }
}
