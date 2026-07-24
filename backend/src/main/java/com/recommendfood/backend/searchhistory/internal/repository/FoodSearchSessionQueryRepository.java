package com.recommendfood.backend.searchhistory.internal.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchSession;

/**
 * 음식 검색 세션의 파생 쿼리로 표현하기 어려운 조회 기능을 정의한다.
 */
public interface FoodSearchSessionQueryRepository {

    /**
     * 회원과 검색 조건 지문이 같고 기준 시각 이후에 생성된 가장 최근 검색 세션을 조회한다.
     *
     * <p>애플리케이션 서비스는 현재 시각에서 중복 허용 시간을 뺀 값을 {@code searchedAfter}로
     * 전달하여 기존 검색 세션을 재사용할 수 있다.</p>
     *
     * @param memberId 검색 세션을 소유한 회원 식별자
     * @param conditionFingerprint 정규화된 검색 조건의 SHA-256 지문
     * @param searchedAfter 조회 범위에 포함할 가장 이른 검색 시각
     * @return 조건에 맞는 가장 최근 검색 세션, 존재하지 않으면 빈 값
     */
    Optional<FoodSearchSession> findLatestDuplicate(
            UUID memberId,
            String conditionFingerprint,
            Instant searchedAfter
    );
}
