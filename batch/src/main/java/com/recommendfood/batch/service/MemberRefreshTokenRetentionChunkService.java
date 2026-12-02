package com.recommendfood.batch.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.batch.repository.MemberRefreshTokenRetentionRepository;

/**
 * 보존기간이 지난 Refresh Token 감사 레코드를 독립 트랜잭션 단위로 삭제한다.
 */
@Service
public class MemberRefreshTokenRetentionChunkService {

    private final MemberRefreshTokenRetentionRepository repository;

    /**
     * Refresh Token 감사 레코드 저장소를 사용하는 chunk 서비스를 생성한다.
     *
     * @param repository 삭제 대상 조회와 물리 삭제를 담당하는 저장소
     */
    public MemberRefreshTokenRetentionChunkService(
            MemberRefreshTokenRetentionRepository repository
    ) {
        this.repository = repository;
    }

    /**
     * family 전체가 기준 시각보다 오래된 토큰을 최대 {@code chunkSize}건 삭제한다.
     *
     * @param cutoff 삭제 대상에서 제외되는 보존 경계 시각
     * @param chunkSize 한 트랜잭션에서 삭제할 최대 토큰 수
     * @return 물리 삭제한 Refresh Token 수
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int deleteChunk(Instant cutoff, int chunkSize) {
        List<UUID> tokenIds = repository.findExpiredTokenIds(cutoff, chunkSize);
        int deleted = repository.deleteTokens(tokenIds);
        BatchProcessingRecorder.add(Map.of("deletedTokens", (long) deleted));
        return deleted;
    }
}
