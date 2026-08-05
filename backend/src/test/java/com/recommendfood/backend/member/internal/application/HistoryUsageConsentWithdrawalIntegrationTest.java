package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.member.internal.domain.HistoryUsageConsentState;
import com.recommendfood.backend.member.internal.domain.MemberHistoryUsageConsent;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.HistoryUsageConsentCommand;
import com.recommendfood.backend.member.internal.repository.MemberHistoryUsageConsentRepository;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;
import com.recommendfood.backend.searchhistory.internal.application.FoodSearchDuplicateCache;
import com.recommendfood.backend.searchhistory.internal.application.FoodSearchHistoryConsentWithdrawalService;
import com.recommendfood.backend.searchhistory.internal.application.HistoryUsageConsentMetrics;
import com.recommendfood.backend.searchhistory.internal.application.FoodSearchPreferenceCache;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchHistoryDeletionRepository;

@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnableConfigurationProperties(HistoryUsageConsentProperties.class)
@TestPropertySource(properties = "app.privacy.history-usage-consent.policy-version=privacy-v1")
@Import({
        HistoryUsageConsentCommandService.class,
        HistoryUsageConsentQueryService.class,
        FoodSearchHistoryConsentWithdrawalService.class,
        HistoryUsageConsentWithdrawalIntegrationTest.ClockConfig.class
})
class HistoryUsageConsentWithdrawalIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-08-03T00:00:00Z");

    @Autowired
    private HistoryUsageConsentCommandService commandService;

    @Autowired
    private MemberProfileRepository memberProfileRepository;

    @Autowired
    private MemberHistoryUsageConsentRepository consentRepository;

    @MockitoBean
    private FoodSearchHistoryDeletionRepository deletionRepository;

    @MockitoBean
    private FoodSearchPreferenceCache preferenceCache;

    @MockitoBean
    private FoodSearchDuplicateCache duplicateCache;

    @MockitoBean
    private HistoryUsageConsentMetrics consentMetrics;

    @DisplayName("캐시 무효화 실패로 철회를 롤백하고 같은 요청의 재시도로 완료한다")
    @Test
    void retriesWithdrawalAfterCleanupFailure() {
        MemberProfile member = memberProfileRepository.saveAndFlush(MemberProfile.create(
                "google",
                "withdrawal-integration",
                "withdrawal@example.com",
                "Withdrawal User",
                "회원",
                null,
                null
        ));
        consentRepository.saveAndFlush(MemberHistoryUsageConsent.consented(
                member.getId(),
                "privacy-v1",
                NOW.minusSeconds(60)
        ));
        doThrow(new IllegalStateException("redis unavailable"))
                .doNothing()
                .when(preferenceCache)
                .evictMember(member.getId());

        assertThatThrownBy(() -> commandService.updateConsent(
                member.getId(),
                new HistoryUsageConsentCommand(false, null)
        ))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("redis unavailable");

        MemberHistoryUsageConsent rolledBack = consentRepository
                .findById(member.getId())
                .orElseThrow();
        assertThat(rolledBack.getState()).isEqualTo(HistoryUsageConsentState.CONSENTED);
        assertThat(rolledBack.getWithdrawnAt()).isNull();

        var result = commandService.updateConsent(
                member.getId(),
                new HistoryUsageConsentCommand(false, null)
        );

        assertThat(result.consented()).isFalse();
        assertThat(consentRepository.findById(member.getId()).orElseThrow().getState())
                .isEqualTo(HistoryUsageConsentState.WITHDRAWN);
        verify(deletionRepository, times(2)).deleteRecommendationEvents(member.getId());
        verify(deletionRepository, times(2)).deleteSelectionEvents(member.getId());
        verify(deletionRepository, times(2)).deletePreferences(member.getId());
        verify(deletionRepository, times(2)).deleteSessions(member.getId());
        verify(preferenceCache, times(2)).evictMember(member.getId());
        verify(duplicateCache).evictMember(member.getId());
    }

    @TestConfiguration
    static class ClockConfig {

        /**
         * 동의 철회 테스트에서 사용할 고정 UTC 시계를 제공한다.
         *
         * @return 고정된 UTC 시계
         */
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
