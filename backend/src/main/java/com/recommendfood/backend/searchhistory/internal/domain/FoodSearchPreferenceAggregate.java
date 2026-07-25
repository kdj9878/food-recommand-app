package com.recommendfood.backend.searchhistory.internal.domain;

import static java.util.Objects.requireNonNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Persistable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;

/**
 * 회원의 검색 이력을 조건별로 합산한 선호 점수를 보존한다.
 *
 * <p>같은 회원과 조건이라도 점수 정책 버전이 다르면 별도의 집계 결과로 저장한다.
 * 원본 검색 이력은 이 엔티티에 포함하지 않으며, {@code calculatedAt}은 집계에 반영된
 * 기준 시각을 나타낸다.</p>
 */
@Entity
@Table(
        name = "food_search_preference_aggregates",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_food_search_preference_member_condition_policy",
                columnNames = {
                        "member_id",
                        "preference_type",
                        "preference_key",
                        "policy_version"
                }
        ),
        indexes = @Index(
                name = "idx_food_search_preference_member_policy",
                columnList = "member_id, policy_version"
        )
)
@Getter
public class FoodSearchPreferenceAggregate implements Persistable<UUID> {

    /**
     * 음식 ID 문자열 또는 검색 조건 코드의 최대 길이.
     */
    private static final int MAX_PREFERENCE_KEY_LENGTH = 100;

    /**
     * 점수 정책 버전 문자열의 최대 길이.
     */
    private static final int MAX_POLICY_VERSION_LENGTH = 30;

    /**
     * 집계 결과 식별자.
     */
    @Id
    private UUID id;

    /**
     * 애플리케이션 할당 ID를 가진 엔티티의 신규 여부.
     */
    @Transient
    private boolean newEntity = true;

    /**
     * 선호 점수를 집계한 회원 식별자.
     */
    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    /**
     * 집계 조건의 종류.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "preference_type", nullable = false, updatable = false, length = 20)
    private FoodSearchPreferenceType preferenceType;

    /**
     * 음식 ID 문자열 또는 요리 유형·카테고리·태그 코드.
     */
    @Column(name = "preference_key", nullable = false, updatable = false, length = MAX_PREFERENCE_KEY_LENGTH)
    private String preferenceKey;

    /**
     * 최근성 가중치를 반영해 합산한 검색 선호 점수.
     */
    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal score;

    /**
     * 점수를 계산할 때 사용한 정책 버전.
     */
    @Column(name = "policy_version", nullable = false, updatable = false, length = MAX_POLICY_VERSION_LENGTH)
    private String policyVersion;

    /**
     * 집계 계산의 기준 시각.
     */
    @Column(name = "calculated_at", nullable = false)
    private Instant calculatedAt;

    /**
     * JPA에서 사용할 기본 생성자이다.
     */
    protected FoodSearchPreferenceAggregate() {
    }

    /**
     * 검색 선호도 집계 결과를 생성한다.
     *
     * @param memberId 집계 대상 회원 식별자
     * @param preferenceType 집계 조건 종류
     * @param preferenceKey 음식 ID 문자열 또는 조건 코드
     * @param score 합산된 검색 선호 점수
     * @param policyVersion 점수 정책 버전
     * @param calculatedAt 집계 계산 기준 시각
     * @return 신규 검색 선호도 집계 결과
     * @throws NullPointerException 필수 값이 없는 경우
     * @throws IllegalArgumentException 조건 키나 정책 버전이 비어 있거나 너무 길고, 점수가 음수인 경우
     */
    public static FoodSearchPreferenceAggregate create(
            UUID memberId,
            FoodSearchPreferenceType preferenceType,
            String preferenceKey,
            BigDecimal score,
            String policyVersion,
            Instant calculatedAt
    ) {
        FoodSearchPreferenceAggregate aggregate = new FoodSearchPreferenceAggregate();
        aggregate.id = UUID.randomUUID();
        aggregate.memberId = requireNonNull(memberId, "회원 ID가 필요합니다.");
        aggregate.preferenceType = requireNonNull(preferenceType, "검색 선호 조건 종류가 필요합니다.");
        aggregate.preferenceKey = requireText(
                preferenceKey,
                MAX_PREFERENCE_KEY_LENGTH,
                "검색 선호 조건 키"
        );
        aggregate.policyVersion = requireText(
                policyVersion,
                MAX_POLICY_VERSION_LENGTH,
                "점수 정책 버전"
        );
        aggregate.updateScore(score, calculatedAt);
        return aggregate;
    }

    /**
     * 집계 점수와 계산 기준 시각을 새 결과로 교체한다.
     *
     * @param score 새로 계산한 검색 선호 점수
     * @param calculatedAt 집계 계산 기준 시각
     * @throws NullPointerException 점수 또는 계산 기준 시각이 없는 경우
     * @throws IllegalArgumentException 점수가 음수인 경우
     */
    public void updateScore(BigDecimal score, Instant calculatedAt) {
        BigDecimal requiredScore = requireNonNull(score, "검색 선호 점수가 필요합니다.");
        if (requiredScore.signum() < 0) {
            throw new IllegalArgumentException("검색 선호 점수는 0 이상이어야 합니다.");
        }
        this.score = requiredScore;
        this.calculatedAt = requireNonNull(calculatedAt, "집계 계산 기준 시각이 필요합니다.");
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

    /**
     * 문자열 필수값을 정리하고 최대 길이를 검증한다.
     *
     * @param value 검증할 문자열
     * @param maxLength 허용할 최대 길이
     * @param fieldName 오류 메시지에 사용할 필드명
     * @return 앞뒤 공백을 제거한 문자열
     * @throws NullPointerException 값이 없는 경우
     * @throws IllegalArgumentException 값이 비어 있거나 최대 길이를 초과한 경우
     */
    private static String requireText(String value, int maxLength, String fieldName) {
        requireNonNull(value, fieldName + "이(가) 필요합니다.");
        String normalized = value.strip();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(fieldName + "은(는) 비어 있을 수 없습니다.");
        }
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(
                    fieldName + "은(는) " + maxLength + "자를 초과할 수 없습니다."
            );
        }
        return normalized;
    }
}
