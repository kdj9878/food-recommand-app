package com.recommendfood.batch.service;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.recommendfood.batch.config.MemberRefreshTokenRetentionProperties;

/**
 * 폐기·만료 Refresh Token 감사 레코드 보존기간을 적용한다.
 */
@Service
public class MemberRefreshTokenRetentionService {

    private static final Logger log = LoggerFactory.getLogger(
            MemberRefreshTokenRetentionService.class
    );

    private final MemberRefreshTokenRetentionProperties properties;
    private final MemberRefreshTokenRetentionChunkService chunkService;

    /**
     * 보존 설정과 chunk 삭제 서비스로 Refresh Token 정리 서비스를 생성한다.
     *
     * @param properties 감사 레코드 보존 기간과 삭제 chunk 설정
     * @param chunkService 독립 트랜잭션 단위 삭제 서비스
     */
    public MemberRefreshTokenRetentionService(
            MemberRefreshTokenRetentionProperties properties,
            MemberRefreshTokenRetentionChunkService chunkService
    ) {
        this.properties = properties;
        this.chunkService = chunkService;
    }

    /**
     * 요청 시각을 기준으로 보존기간이 지난 Refresh Token 감사 레코드를 삭제한다.
     *
     * @param requestedAt 보존 경계를 계산할 Job 요청 시각
     * @return 모든 chunk에서 물리 삭제한 Refresh Token 수
     */
    public int retain(Instant requestedAt) {
        Instant cutoff = requestedAt.minus(properties.retentionPeriod());
        int total = 0;
        int deleted;
        do {
            deleted = chunkService.deleteChunk(
                    cutoff,
                    properties.deleteChunkSize()
            );
            total += deleted;
        } while (deleted == properties.deleteChunkSize());
        if (total == 0) {
            // 정상 무삭제 실행과 삭제 처리 완료의 운영 로그 구분
            log.info("물리 삭제할 Refresh Token 감사 레코드가 없습니다. cutoff={}", cutoff);
            return 0;
        }
        log.info(
                "Refresh Token 감사 레코드 보존 작업을 완료했습니다. cutoff={}, deletedTokenCount={}",
                cutoff,
                total
        );
        return total;
    }
}
