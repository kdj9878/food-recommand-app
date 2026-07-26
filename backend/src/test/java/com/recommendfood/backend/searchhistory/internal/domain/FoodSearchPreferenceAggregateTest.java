package com.recommendfood.backend.searchhistory.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FoodSearchPreferenceAggregateTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant CALCULATED_AT = Instant.parse("2026-07-25T12:00:00Z");

    @DisplayName("회원과 조건 및 정책 버전으로 검색 선호도 집계 결과를 생성한다")
    @Test
    void createsPreferenceAggregate() {
        FoodSearchPreferenceAggregate aggregate = FoodSearchPreferenceAggregate.create(
                MEMBER_ID,
                FoodSearchPreferenceType.CUISINE_TYPE,
                " JP ",
                new BigDecimal("4.50000000"),
                " v1 ",
                CALCULATED_AT
        );

        assertThat(aggregate.getId()).isNotNull();
        assertThat(aggregate.getMemberId()).isEqualTo(MEMBER_ID);
        assertThat(aggregate.getPreferenceType())
                .isEqualTo(FoodSearchPreferenceType.CUISINE_TYPE);
        assertThat(aggregate.getPreferenceKey()).isEqualTo("JP");
        assertThat(aggregate.getScore()).isEqualByComparingTo("4.50000000");
        assertThat(aggregate.getPolicyVersion()).isEqualTo("v1");
        assertThat(aggregate.getCalculatedAt()).isEqualTo(CALCULATED_AT);
        assertThat(aggregate.isNew()).isTrue();
    }

    @DisplayName("재집계한 점수와 계산 기준 시각으로 기존 값을 교체한다")
    @Test
    void updatesScoreAndCalculatedAt() {
        FoodSearchPreferenceAggregate aggregate = aggregate();
        Instant recalculatedAt = CALCULATED_AT.plusSeconds(60);

        aggregate.updateScore(new BigDecimal("5.25000000"), recalculatedAt);

        assertThat(aggregate.getScore()).isEqualByComparingTo("5.25000000");
        assertThat(aggregate.getCalculatedAt()).isEqualTo(recalculatedAt);
    }

    @DisplayName("검색 선호 점수는 음수일 수 없다")
    @Test
    void rejectsNegativeScore() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> aggregate().updateScore(
                        new BigDecimal("-0.00000001"),
                        CALCULATED_AT
                ))
                .withMessage("검색 선호 점수: 값은 0 이상이어야 합니다.");
    }

    @DisplayName("조건 키와 정책 버전은 비어 있을 수 없다")
    @Test
    void rejectsBlankKeyAndPolicyVersion() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> FoodSearchPreferenceAggregate.create(
                        MEMBER_ID,
                        FoodSearchPreferenceType.TAG,
                        " ",
                        BigDecimal.ONE,
                        "v1",
                        CALCULATED_AT
                ));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> FoodSearchPreferenceAggregate.create(
                        MEMBER_ID,
                        FoodSearchPreferenceType.TAG,
                        "HOT",
                        BigDecimal.ONE,
                        " ",
                        CALCULATED_AT
                ));
    }

    @DisplayName("조건 키와 정책 버전은 허용된 최대 길이를 초과할 수 없다")
    @Test
    void rejectsTooLongKeyAndPolicyVersion() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> FoodSearchPreferenceAggregate.create(
                        MEMBER_ID,
                        FoodSearchPreferenceType.TAG,
                        "A".repeat(101),
                        BigDecimal.ONE,
                        "v1",
                        CALCULATED_AT
                ))
                .withMessage("검색 선호 조건 키: 100자를 초과할 수 없습니다.");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> FoodSearchPreferenceAggregate.create(
                        MEMBER_ID,
                        FoodSearchPreferenceType.TAG,
                        "HOT",
                        BigDecimal.ONE,
                        "v".repeat(31),
                        CALCULATED_AT
                ))
                .withMessage("점수 정책 버전: 30자를 초과할 수 없습니다.");
    }

    @DisplayName("조건 키와 정책 버전은 최대 길이까지 허용하고 0점도 저장한다")
    @Test
    void acceptsBoundaryValues() {
        FoodSearchPreferenceAggregate aggregate = FoodSearchPreferenceAggregate.create(
                MEMBER_ID,
                FoodSearchPreferenceType.FOOD,
                "A".repeat(100),
                BigDecimal.ZERO,
                "v".repeat(30),
                CALCULATED_AT
        );

        assertThat(aggregate.getPreferenceKey()).hasSize(100);
        assertThat(aggregate.getPolicyVersion()).hasSize(30);
        assertThat(aggregate.getScore()).isZero();
    }

    @DisplayName("집계 필수 값은 null일 수 없다")
    @Test
    void rejectsNullRequiredValues() {
        assertThatNullPointerException()
                .isThrownBy(() -> FoodSearchPreferenceAggregate.create(
                        null,
                        FoodSearchPreferenceType.TAG,
                        "HOT",
                        BigDecimal.ONE,
                        "v1",
                        CALCULATED_AT
                ))
                .withMessage("회원 ID가 필요합니다.");
        assertThatNullPointerException()
                .isThrownBy(() -> FoodSearchPreferenceAggregate.create(
                        MEMBER_ID,
                        null,
                        "HOT",
                        BigDecimal.ONE,
                        "v1",
                        CALCULATED_AT
                ))
                .withMessage("검색 선호 조건 종류가 필요합니다.");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> FoodSearchPreferenceAggregate.create(
                        MEMBER_ID,
                        FoodSearchPreferenceType.TAG,
                        null,
                        BigDecimal.ONE,
                        "v1",
                        CALCULATED_AT
                ))
                .withMessage("검색 선호 조건 키: 값은 비어 있을 수 없습니다.");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> FoodSearchPreferenceAggregate.create(
                        MEMBER_ID,
                        FoodSearchPreferenceType.TAG,
                        "HOT",
                        BigDecimal.ONE,
                        null,
                        CALCULATED_AT
                ))
                .withMessage("점수 정책 버전: 값은 비어 있을 수 없습니다.");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> aggregate().updateScore(null, CALCULATED_AT))
                .withMessage("검색 선호 점수: 값은 0 이상이어야 합니다.");
        assertThatNullPointerException()
                .isThrownBy(() -> aggregate().updateScore(BigDecimal.ONE, null))
                .withMessage("집계 계산 기준 시각이 필요합니다.");
    }

    private FoodSearchPreferenceAggregate aggregate() {
        return FoodSearchPreferenceAggregate.create(
                MEMBER_ID,
                FoodSearchPreferenceType.TAG,
                "HOT",
                BigDecimal.ONE,
                "v1",
                CALCULATED_AT
        );
    }
}
