package com.recommendfood.backend.searchhistory.internal.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.Objects;
import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원이 확정한 한 번의 음식 검색과 당시 검색 결과를 보존한다.
 *
 * <p>자동완성이나 필터 미리보기 요청은 이 엔티티의 대상이 아니다. 검색 조건은
 * {@link FoodSearchCondition}을 통해 정규화하며, 생성된 조건 지문은 동일 회원의 최근
 * 중복 검색을 조회하는 데 사용한다.</p>
 */
@Entity
@Table(
        name = "food_search_sessions",
        indexes = {
                @Index(
                        name = "idx_food_search_session_duplicate",
                        columnList = "member_id, condition_fingerprint, searched_at"
                ),
                @Index(
                        name = "idx_food_search_session_retention",
                        columnList = "searched_at, id"
                )
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FoodSearchSession {

    /**
     * 검색 세션 식별자.
     */
    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    /**
     * 검색을 확정한 회원 식별자.
     */
    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    /**
     * 공백과 Unicode 표현을 정리한 원본 검색어.
     */
    @Column(nullable = false, length = 100)
    private String query;

    /**
     * 중복 판정과 집계에 사용할 검색어.
     */
    @Column(name = "normalized_query", nullable = false, length = 100)
    private String normalizedQuery;

    /**
     * 중복 제거 및 정렬 후 쉼표로 연결한 요리 유형 코드.
     */
    @Column(name = "cuisine_type_codes", nullable = false, length = 500)
    private String cuisineTypeCodes;

    /**
     * 중복 제거 및 정렬 후 쉼표로 연결한 카테고리 코드.
     */
    @Column(name = "category_codes", nullable = false, length = 500)
    private String categoryCodes;

    /**
     * 중복 제거 및 정렬 후 쉼표로 연결한 태그 코드.
     */
    @Column(name = "tag_codes", nullable = false, length = 1000)
    private String tagCodes;

    /**
     * 검색어와 모든 필터 조건을 나타내는 64자리 SHA-256 지문.
     */
    @Column(name = "condition_fingerprint", nullable = false, updatable = false, length = 64)
    private String conditionFingerprint;

    /**
     * 확정 검색 당시 반환된 음식 개수.
     */
    @Column(name = "result_count", nullable = false)
    private int resultCount;

    /**
     * 서버가 기록한 확정 검색 시각.
     */
    @Column(name = "searched_at", nullable = false, updatable = false)
    private Instant searchedAt;

    /**
     * 회원이 확정한 음식 검색 세션을 생성한다.
     *
     * <p>검색어와 필터는 {@link FoodSearchCondition#create(String, Collection, Collection, Collection)}
     * 규칙으로 정규화된다. 세션 ID는 엔티티를 저장할 때 생성한다.</p>
     *
     * @param memberId 검색을 확정한 회원 식별자
     * @param query 사용자가 입력한 검색어
     * @param cuisineTypeCodes 선택한 요리 유형 코드
     * @param categoryCodes 선택한 카테고리 코드
     * @param tagCodes 선택한 태그 코드
     * @param resultCount 확정 검색의 결과 개수
     * @param searchedAt 서버가 기록한 검색 시각
     * @return 저장 가능한 음식 검색 세션
     * @throws NullPointerException 회원 식별자 또는 검색 시각이 없는 경우
     * @throws IllegalArgumentException 결과 개수가 음수이거나 검색 조건이 유효하지 않은 경우
     */
    public static FoodSearchSession create(
            UUID memberId,
            String query,
            Collection<String> cuisineTypeCodes,
            Collection<String> categoryCodes,
            Collection<String> tagCodes,
            int resultCount,
            Instant searchedAt
    ) {
        if (resultCount < 0) {
            throw new IllegalArgumentException("검색 결과 개수는 0 이상이어야 합니다.");
        }

        FoodSearchCondition condition = FoodSearchCondition.create(
                query,
                cuisineTypeCodes,
                categoryCodes,
                tagCodes
        );
        FoodSearchSession session = new FoodSearchSession();
        session.memberId = Objects.requireNonNull(memberId, "회원 ID가 필요합니다.");
        session.query = condition.query();
        session.normalizedQuery = condition.normalizedQuery();
        session.cuisineTypeCodes = condition.cuisineTypeCodes();
        session.categoryCodes = condition.categoryCodes();
        session.tagCodes = condition.tagCodes();
        session.conditionFingerprint = condition.fingerprint();
        session.resultCount = resultCount;
        session.searchedAt = Objects.requireNonNull(searchedAt, "검색 시각이 필요합니다.");
        return session;
    }
}
