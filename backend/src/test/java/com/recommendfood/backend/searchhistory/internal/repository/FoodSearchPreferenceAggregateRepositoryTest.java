package com.recommendfood.backend.searchhistory.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchPreferenceAggregate;
import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchPreferenceType;

@DataJpaTest
class FoodSearchPreferenceAggregateRepositoryTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant CALCULATED_AT = Instant.parse("2026-07-25T12:00:00Z");

    @Autowired
    FoodSearchPreferenceAggregateRepository repository;

    @DisplayName("회원과 정책 버전으로 조건별 검색 선호도 집계를 조회한다")
    @Test
    void findsAggregatesByMemberAndPolicyVersion() {
        repository.saveAndFlush(aggregate(MEMBER_ID, "v1", "JP"));
        repository.saveAndFlush(aggregate(MEMBER_ID, "v2", "KR"));
        repository.saveAndFlush(aggregate(UUID.randomUUID(), "v1", "CN"));

        assertThat(repository.findAllByMemberIdAndPolicyVersion(MEMBER_ID, "v1"))
                .singleElement()
                .satisfies(aggregate -> {
                    assertThat(aggregate.getPreferenceKey()).isEqualTo("JP");
                    assertThat(aggregate.isNew()).isFalse();
                });
    }

    @DisplayName("회원과 정책 버전에 해당하는 집계 결과만 일괄 삭제한다")
    @Test
    void deletesAggregationResultsByMemberAndPolicyVersion() {
        repository.saveAndFlush(aggregate(MEMBER_ID, "v1", "JP"));
        FoodSearchPreferenceAggregate retainedPolicy =
                repository.saveAndFlush(aggregate(MEMBER_ID, "v2", "KR"));
        FoodSearchPreferenceAggregate retainedMember =
                repository.saveAndFlush(aggregate(UUID.randomUUID(), "v1", "CN"));

        int deletedCount = repository.deleteAggregationResults(MEMBER_ID, "v1");

        assertThat(deletedCount).isEqualTo(1);
        assertThat(repository.findAll())
                .extracting(FoodSearchPreferenceAggregate::getId)
                .containsExactlyInAnyOrder(
                        retainedPolicy.getId(),
                        retainedMember.getId()
                );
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
