package com.recommendfood.backend.searchhistory.internal.application;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.sql.Timestamp;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.searchhistory.internal.repository.FoodRecentSelectionProjection;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSelectionEventRepository;

/**
 * 회원의 추천 후보별 마지막 음식 선택 시각을 일괄 조회한다.
 */
@Service
public class FoodRecentSelectionQueryService {

    private final FoodSelectionEventRepository repository;

    /**
     * 최근 음식 선택 조회 서비스를 생성한다.
     *
     * @param repository 음식 선택 이벤트 읽기 저장소
     */
    public FoodRecentSelectionQueryService(FoodSelectionEventRepository repository) {
        this.repository = repository;
    }

    /**
     * 선택 이력이 존재하는 후보 음식의 마지막 선택 시각을 반환한다.
     *
     * <p>확정 검색 선택과 개인화 추천 선택을 단일 쿼리로 합산한다. 후보가 비어 있으면
     * DB에 접근하지 않으며 선택 이력이 없는 음식은 반환 맵에 포함하지 않는다.</p>
     *
     * @param memberId 추천을 요청한 회원 식별자
     * @param foodIds 추천 후보 음식 식별자 집합
     * @return 음식 ID를 키로 사용하는 마지막 선택 시각
     */
    @Transactional(readOnly = true)
    public Map<Long, Instant> findLatestSelections(UUID memberId, Set<Long> foodIds) {
        if (foodIds.isEmpty()) {
            return Map.of();
        }
        return repository.findLatestSelections(memberId, foodIds)
                .stream()
                .collect(Collectors.toUnmodifiableMap(
                        FoodRecentSelectionProjection::getFoodId,
                        projection -> toInstant(projection.getLastSelectedAt())
                ));
    }

    private Instant toInstant(Object value) {
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof OffsetDateTime offsetDateTime) {
            return offsetDateTime.toInstant();
        }
        if (value instanceof LocalDateTime localDateTime) {
            return localDateTime.toInstant(ZoneOffset.UTC);
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }
        throw new IllegalStateException(
                "지원하지 않는 최근 선택 시각 타입입니다: "
                        + value.getClass().getName()
        );
    }
}
