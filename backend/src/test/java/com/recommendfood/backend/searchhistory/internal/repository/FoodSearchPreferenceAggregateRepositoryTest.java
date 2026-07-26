package com.recommendfood.backend.searchhistory.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregate;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceType;

@DataJpaTest
class FoodSearchPreferenceAggregateRepositoryTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant CALCULATED_AT = Instant.parse("2026-07-25T12:00:00Z");

    @Autowired
    FoodSearchPreferenceAggregateRepository repository;

    @Autowired
    TestEntityManager entityManager;

    @DisplayName("회원과 정책 버전으로 조건별 검색 선호도 집계를 조회한다")
    @Test
    void findsAggregatesByMemberAndPolicyVersion() {
        entityManager.persistAndFlush(aggregate(MEMBER_ID, "v1", "JP"));
        entityManager.persistAndFlush(aggregate(MEMBER_ID, "v2", "KR"));
        entityManager.persistAndFlush(aggregate(UUID.randomUUID(), "v1", "CN"));

        assertThat(repository.findAllByMemberIdAndPolicyVersion(MEMBER_ID, "v1"))
                .singleElement()
                .satisfies(aggregate -> {
                    assertThat(aggregate.getPreferenceKey()).isEqualTo("JP");
                    assertThat(aggregate.isNew()).isFalse();
                });
    }

    private FoodSearchPreferenceAggregate aggregate(
            UUID memberId,
            String policyVersion,
            String preferenceKey
    ) {
        return FoodSearchPreferenceAggregate.create(
                memberId,
                FoodSearchPreferenceType.CUISINE_TYPE,
                preferenceKey,
                new BigDecimal("4.50000000"),
                policyVersion,
                CALCULATED_AT
        );
    }
}
