package com.recommendfood.backend.searchhistory.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import jakarta.persistence.PersistenceException;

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

    @DisplayName("정책 버전별 집계 회원 수와 최신 계산 시각을 조회한다")
    @Test
    void summarizesAggregatesByPolicyVersion() {
        UUID anotherMemberId =
                UUID.fromString("22222222-2222-2222-2222-222222222222");
        entityManager.persist(aggregate(MEMBER_ID, "v2", "JP", CALCULATED_AT));
        entityManager.persist(aggregate(MEMBER_ID, "v2", "SPICY", CALCULATED_AT));
        entityManager.persist(aggregate(
                anotherMemberId,
                "v2",
                "KR",
                CALCULATED_AT.plusSeconds(60)
        ));
        entityManager.persist(aggregate(
                UUID.randomUUID(),
                "v1",
                "CN",
                CALCULATED_AT.plusSeconds(120)
        ));
        entityManager.flush();

        assertThat(repository.countMembersByPolicyVersion("v2")).isEqualTo(2);
        assertThat(repository.findLatestCalculatedAtByPolicyVersion("v2"))
                .contains(CALCULATED_AT.plusSeconds(60));
        assertThat(repository.countMembersByPolicyVersion("missing")).isZero();
        assertThat(repository.findLatestCalculatedAtByPolicyVersion("missing")).isEmpty();
    }

    @DisplayName("같은 회원·조건·정책 버전의 선호도 집계를 중복 저장할 수 없다")
    @Test
    void enforcesMemberConditionPolicyUniqueness() {
        entityManager.persistAndFlush(aggregate(MEMBER_ID, "v2", "JP"));

        assertThatThrownBy(() -> entityManager.persistAndFlush(
                aggregate(MEMBER_ID, "v2", "JP")
        )).isInstanceOf(PersistenceException.class);
    }

    private FoodSearchPreferenceAggregate aggregate(
            UUID memberId,
            String policyVersion,
            String preferenceKey
    ) {
        return aggregate(memberId, policyVersion, preferenceKey, CALCULATED_AT);
    }

    private FoodSearchPreferenceAggregate aggregate(
            UUID memberId,
            String policyVersion,
            String preferenceKey,
            Instant calculatedAt
    ) {
        return FoodSearchPreferenceAggregate.create(
                memberId,
                FoodSearchPreferenceType.CUISINE_TYPE,
                preferenceKey,
                new BigDecimal("4.50000000"),
                policyVersion,
                calculatedAt
        );
    }
}
