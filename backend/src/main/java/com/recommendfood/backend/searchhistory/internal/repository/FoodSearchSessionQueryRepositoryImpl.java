package com.recommendfood.backend.searchhistory.internal.repository;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchSession;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

/**
 * JPQL을 사용하여 음식 검색 세션의 커스텀 조회를 수행한다.
 */
@RequiredArgsConstructor
public class FoodSearchSessionQueryRepositoryImpl implements FoodSearchSessionQueryRepository {

    private final EntityManager entityManager;

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<FoodSearchSession> findLatestDuplicate(
            UUID memberId,
            String conditionFingerprint,
            Instant searchedAfter
    ) {
        Objects.requireNonNull(memberId, "회원 ID가 필요합니다.");
        Objects.requireNonNull(conditionFingerprint, "검색 조건 지문이 필요합니다.");
        Objects.requireNonNull(searchedAfter, "검색 기준 시각이 필요합니다.");

        return entityManager.createQuery("""
                        select session
                        from FoodSearchSession session
                        where session.memberId = :memberId
                          and session.conditionFingerprint = :conditionFingerprint
                          and session.searchedAt >= :searchedAfter
                        order by session.searchedAt desc
                        """, FoodSearchSession.class)
                .setParameter("memberId", memberId)
                .setParameter("conditionFingerprint", conditionFingerprint)
                .setParameter("searchedAfter", searchedAfter)
                .setMaxResults(1)
                .getResultStream()
                .findFirst();
    }
}
