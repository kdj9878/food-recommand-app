package com.recommendfood.batch.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.batch.repository.MemberTombstoneRetentionRepository;

/**
 * 보존기간이 지난 탈퇴 회원을 독립 트랜잭션 단위로 물리 삭제한다.
 */
@Service
public class MemberTombstoneRetentionChunkService {

    private final MemberTombstoneRetentionRepository repository;

    /**
     * 탈퇴 회원 tombstone 저장소를 사용하는 chunk 서비스를 생성한다.
     *
     * @param repository 삭제 대상 조회와 물리 삭제를 담당하는 저장소
     */
    public MemberTombstoneRetentionChunkService(
            MemberTombstoneRetentionRepository repository
    ) {
        this.repository = repository;
    }

    /**
     * 기준 시각보다 오래된 탈퇴 회원을 최대 {@code chunkSize}명 물리 삭제한다.
     *
     * <p>회원 FK를 참조하는 폐기 Refresh Token을 먼저 삭제한 뒤 회원 tombstone을 삭제한다.
     * 각 호출은 독립 트랜잭션으로 커밋되어 후속 chunk 실패 시에도 앞선 결과를 유지한다.</p>
     *
     * @param cutoff 삭제 대상에서 제외되는 보존 경계 시각
     * @param chunkSize 한 트랜잭션에서 삭제할 최대 회원 수
     * @return 물리 삭제한 회원 수
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int deleteChunk(Instant cutoff, int chunkSize) {
        List<UUID> memberIds = repository.findExpiredMemberIds(cutoff, chunkSize);
        repository.deleteRefreshTokens(memberIds);
        int deleted = repository.deleteMembers(memberIds);
        BatchProcessingRecorder.add(Map.of("deletedMembers", (long) deleted));
        return deleted;
    }
}
