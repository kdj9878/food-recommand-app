package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.recommendfood.batch.repository.FoodSearchSessionBatchRepository;
import com.recommendfood.batch.repository.FoodSearchPreferenceAggregateRepository;
import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;
import com.recommendfood.batch.config.HistoryUsageConsentBatchProperties;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregate;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceType;
import com.recommendfood.common.domain.searchhistory.FoodSearchSession;

/**
 * 검색 선호도 집계 대상의 이력 활용 동의 조건을 H2 DB로 검증한다.
 */
@DataJpaTest
class FoodSearchPreferenceConsentDatabaseIntegrationTest {

    private static final Instant SEARCHED_AT = Instant.parse("2026-08-02T00:00:00Z");

    @Autowired
    private FoodSearchSessionBatchRepository sessionRepository;

    @Autowired
    private FoodSearchPreferenceAggregateRepository aggregateRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DisplayName("현재 정책에 동의한 회원만 검색 선호도 집계 대상에 포함한다")
    @Test
    void countsOnlyMembersConsentedToCurrentPolicy() {
        UUID consentedMemberId = UUID.randomUUID();
        UUID withdrawnMemberId = UUID.randomUUID();
        UUID oldPolicyMemberId = UUID.randomUUID();
        sessionRepository.saveAllAndFlush(List.of(
                session(consentedMemberId),
                session(withdrawnMemberId),
                session(oldPolicyMemberId)
        ));
        insertConsent(consentedMemberId, "CONSENTED", "privacy-v1");
        insertConsent(withdrawnMemberId, "WITHDRAWN", "privacy-v1");
        insertConsent(oldPolicyMemberId, "CONSENTED", "privacy-v0");

        long targetCount = sessionRepository.countAggregationTargetMembers(
                SEARCHED_AT.minusSeconds(1),
                "privacy-v1"
        );

        assertThat(targetCount).isEqualTo(1);
    }

    @DisplayName("미동의 회원의 기존 정책별 집계를 모두 삭제한다")
    @Test
    void deletesExistingAggregatesForMembersWithoutCurrentConsent() {
        UUID consentedMemberId = UUID.randomUUID();
        UUID withdrawnMemberId = UUID.randomUUID();
        insertConsent(consentedMemberId, "CONSENTED", "privacy-v1");
        insertConsent(withdrawnMemberId, "WITHDRAWN", "privacy-v1");
        aggregateRepository.saveAllAndFlush(List.of(
                aggregate(consentedMemberId, "v1"),
                aggregate(withdrawnMemberId, "v1"),
                aggregate(withdrawnMemberId, "v0")
        ));

        int memberCount = cleanupService().cleanup();

        assertThat(memberCount).isEqualTo(1);
        assertThat(aggregateRepository.findAll())
                .extracting(FoodSearchPreferenceAggregate::getMemberId)
                .containsExactly(consentedMemberId);
    }

    /** 현재 상태와 정책 버전을 가진 동의 행을 저장한다. */
    private void insertConsent(UUID memberId, String state, String policyVersion) {
        jdbcTemplate.update(
                """
                insert into member_history_usage_consents (
                    member_id, state, policy_version
                ) values (?, ?, ?)
                """,
                memberId,
                state,
                policyVersion
        );
    }

    /** 지정한 회원의 집계 대상 검색 세션을 생성한다. */
    private FoodSearchSession session(UUID memberId) {
        return FoodSearchSession.create(
                UUID.randomUUID(),
                memberId,
                "라멘",
                List.of("JP"),
                List.of("NOODLE"),
                List.of("HOT"),
                1,
                SEARCHED_AT
        );
    }

    /** 지정한 회원과 점수 정책 버전의 기존 집계 결과를 생성한다. */
    private FoodSearchPreferenceAggregate aggregate(UUID memberId, String policyVersion) {
        return FoodSearchPreferenceAggregate.create(
                memberId,
                FoodSearchPreferenceType.CATEGORY,
                "NOODLE-" + policyVersion,
                BigDecimal.ONE,
                policyVersion,
                SEARCHED_AT
        );
    }

    /** 테스트 정책과 no-op 캐시 무효화를 사용하는 미동의 집계 정리 서비스를 생성한다. */
    private FoodSearchPreferenceConsentCleanupService cleanupService() {
        return new FoodSearchPreferenceConsentCleanupService(
                aggregateRepository,
                (memberId, policyVersion) -> { },
                new FoodSearchPreferenceAggregationProperties(
                        true,
                        "0 0 5 * * *",
                        100,
                        BigDecimal.valueOf(4),
                        BigDecimal.valueOf(3),
                        BigDecimal.valueOf(2),
                        BigDecimal.ONE,
                        Duration.ofDays(30),
                        Duration.ofDays(90),
                        "v1"
                ),
                new HistoryUsageConsentBatchProperties("privacy-v1")
        );
    }
}
