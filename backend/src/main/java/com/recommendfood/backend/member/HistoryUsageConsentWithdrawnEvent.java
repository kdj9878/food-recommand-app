package com.recommendfood.backend.member;

import java.time.Instant;
import java.util.UUID;

/**
 * 회원이 검색·행동 이력 활용 동의를 철회했음을 알리는 공개 이벤트
 *
 * @param memberId 동의를 철회한 회원 ID
 * @param withdrawnAt 철회 시각
 */
public record HistoryUsageConsentWithdrawnEvent(
        UUID memberId,
        Instant withdrawnAt
) {
}
