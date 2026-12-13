package com.recommendfood.common.domain.searchhistory;

import com.recommendfood.common.localization.ContentLanguage;

import java.time.Instant;
import java.util.Collection;
import java.util.Objects;
import java.util.UUID;

import org.springframework.data.domain.Persistable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;

/**
 * 회원이 확정한 한 번의 음식 검색과 당시 검색 결과를 보존한다.
 *
 * <p>자동완성이나 필터 미리보기 요청은 이 엔티티의 대상이 아니다. 검색 조건은
 * {@link FoodSearchCondition}을 통해 정규화하며, 생성된 조건 지문은 Redis 중복 키를
 * 구성하는 데 사용한다.</p>
 */
@Entity
@Table(
        name = "food_search_sessions",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_food_search_session_id_member",
                columnNames = {"id", "member_id"}
        ),
        indexes = {
                @Index(
                        name = "idx_food_search_session_retention",
                        columnList = "searched_at, id"
                ),
                @Index(
                        name = "idx_food_search_session_member_searched",
                        columnList = "member_id, searched_at, id"
                )
        }
)
@Getter
public class FoodSearchSession implements Persistable<UUID> {

    /**
     * 검색 세션 식별자.
     */
    @Id
    private UUID id;

    /**
     * 애플리케이션 할당 ID를 가진 신규 엔티티가 JPA {@code merge}가 아닌 {@code persist}를
     * 사용하도록 하는 상태값이다.
     */
    @Transient
    private boolean newEntity = true;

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

    /** 검색 결과를 조회한 언어. 기존 행과 호출은 ko로 유지. */
    @Column(name = "query_locale", nullable = false, length = 8)
    private String queryLocale = "ko";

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
     * JPA에서 사용할 기본 생성자이다.
     */
    protected FoodSearchSession() {
    }

    /**
     * 회원이 확정한 음식 검색 세션을 생성한다.
     *
     * <p>검색어와 필터는 {@link FoodSearchCondition#create(String, Collection, Collection, Collection)}
     * 규칙으로 정규화된다. 세션 ID는 생성 시 애플리케이션에서 할당한다.</p>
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
        return create(
                UUID.randomUUID(),
                memberId,
                query,
                cuisineTypeCodes,
                categoryCodes,
                tagCodes,
                resultCount,
                searchedAt
        );
    }

    /**
     * 미리 생성한 세션 ID로 회원의 확정 검색 세션을 생성한다.
     *
     * @param id 검색 세션 식별자
     * @param memberId 검색을 확정한 회원 식별자
     * @param query 사용자가 입력한 검색어
     * @param cuisineTypeCodes 선택한 요리 유형 코드
     * @param categoryCodes 선택한 카테고리 코드
     * @param tagCodes 선택한 태그 코드
     * @param resultCount 확정 검색의 결과 개수
     * @param searchedAt 서버가 기록한 검색 시각
     * @return 저장 가능한 음식 검색 세션
     * @throws NullPointerException 검색 세션 ID, 회원 ID 또는 검색 시각이 없는 경우
     * @throws IllegalArgumentException 결과 개수가 음수이거나 검색 조건이 유효하지 않은 경우
     */
    public static FoodSearchSession create(
            UUID id,
            UUID memberId,
            String query,
            Collection<String> cuisineTypeCodes,
            Collection<String> categoryCodes,
            Collection<String> tagCodes,
            int resultCount,
            Instant searchedAt
    ) {
        return create(id, memberId, query, cuisineTypeCodes, categoryCodes, tagCodes,
                resultCount, searchedAt, ContentLanguage.KOREAN);
    }

    /**
     * 조회 당시 언어를 보존하는 검색 세션을 생성한다.
     *
     * <p>기존 한국어 생성 경로의 지문·식별자 계약을 유지한다.</p>
     *
     * @param id 세션 식별자
     * @param memberId 회원 식별자
     * @param query 원본 검색어
     * @param cuisineTypeCodes 요리 유형 코드
     * @param categoryCodes 카테고리 코드
     * @param tagCodes 태그 코드
     * @param resultCount 결과 개수
     * @param searchedAt 고정된 서버 기록 시각
     * @param language 조회 언어. null 불가
     * @return 저장 가능한 언어별 검색 세션
     * @throws NullPointerException 세션 ID, 회원 ID, 검색 시각 또는 언어가 없는 경우
     * @throws IllegalArgumentException 결과 개수가 음수이거나 검색 조건이 유효하지 않은 경우
     */
    public static FoodSearchSession create(UUID id, UUID memberId, String query,
            Collection<String> cuisineTypeCodes, Collection<String> categoryCodes, Collection<String> tagCodes,
            int resultCount, Instant searchedAt, ContentLanguage language) {
        if (resultCount < 0) {
            throw new IllegalArgumentException("검색 결과 개수는 0 이상이어야 합니다.");
        }

        FoodSearchCondition condition = FoodSearchCondition.create(
                query,
                cuisineTypeCodes,
                categoryCodes,
                tagCodes,
                language
        );
        FoodSearchSession session = new FoodSearchSession();
        session.id = Objects.requireNonNull(id, "검색 세션 ID가 필요합니다.");
        session.memberId = Objects.requireNonNull(memberId, "회원 ID가 필요합니다.");
        session.query = condition.query();
        session.normalizedQuery = condition.normalizedQuery();
        session.queryLocale = language.tag();
        session.cuisineTypeCodes = condition.cuisineTypeCodes();
        session.categoryCodes = condition.categoryCodes();
        session.tagCodes = condition.tagCodes();
        session.conditionFingerprint = condition.fingerprint();
        session.resultCount = resultCount;
        session.searchedAt = Objects.requireNonNull(searchedAt, "검색 시각이 필요합니다.");
        return session;
    }

    /**
     * Spring Data JPA에 현재 엔티티가 신규 저장 대상임을 알린다.
     *
     * @return 아직 영속화되지 않은 엔티티이면 {@code true}
     */
    @Override
    public boolean isNew() {
        return newEntity;
    }

    /**
     * 조회 또는 최초 저장이 완료된 엔티티를 기존 엔티티 상태로 변경한다.
     */
    @PostLoad
    @PostPersist
    private void markNotNew() {
        newEntity = false;
    }
}
