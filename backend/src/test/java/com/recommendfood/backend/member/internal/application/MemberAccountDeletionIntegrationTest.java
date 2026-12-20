package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.recommendfood.backend.common.AuthProperties;
import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.food.FoodCatalog;
import com.recommendfood.backend.likes.internal.application.LikedFoodsService;
import com.recommendfood.backend.likes.internal.domain.LikedFood;
import com.recommendfood.backend.likes.internal.repository.LikedFoodRepository;
import com.recommendfood.backend.member.internal.domain.MemberHistoryUsageConsent;
import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;
import com.recommendfood.backend.member.internal.domain.MemberConsent;
import com.recommendfood.backend.member.internal.domain.MemberConsentDecision;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.domain.MemberRefreshToken;
import com.recommendfood.backend.member.internal.domain.MemberStatus;
import com.recommendfood.backend.member.internal.domain.RefreshTokenRevocationReason;
import com.recommendfood.backend.member.internal.repository.MemberHistoryUsageConsentRepository;
import com.recommendfood.backend.member.internal.repository.ConsentDocumentRepository;
import com.recommendfood.backend.member.internal.repository.MemberConsentRepository;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;
import com.recommendfood.backend.member.internal.repository.MemberRefreshTokenRepository;
import com.recommendfood.backend.searchhistory.internal.application.FoodSearchDuplicateCache;
import com.recommendfood.backend.searchhistory.internal.application.FoodSearchHistoryMemberDeletionService;
import com.recommendfood.backend.searchhistory.internal.application.FoodSearchPreferenceCache;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchHistoryDeletionRepository;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationExposureEvent;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregate;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceType;
import com.recommendfood.common.domain.searchhistory.FoodSearchSession;
import com.recommendfood.common.domain.searchhistory.FoodSelectionEvent;

@DataJpaTest
@Import({
        MemberService.class,
        RefreshTokenService.class,
        LikedFoodsService.class,
        FoodSearchHistoryMemberDeletionService.class,
        FoodSearchHistoryDeletionRepository.class,
        MemberAccountDeletionIntegrationTest.Config.class
})
class MemberAccountDeletionIntegrationTest {

    private static final Instant AGREED_AT = Instant.parse("2026-08-03T00:00:00Z");

    @Autowired
    private MemberService memberService;

    @Autowired
    private MemberProfileRepository memberProfileRepository;

    @Autowired
    private MemberHistoryUsageConsentRepository consentRepository;

    @Autowired
    private ConsentDocumentRepository consentDocumentRepository;

    @Autowired
    private MemberConsentRepository memberConsentRepository;

    @Autowired
    private MemberRefreshTokenRepository refreshTokenRepository;

    @Autowired
    private LikedFoodRepository likedFoodRepository;

    @Autowired
    private TestEntityManager entityManager;

    @MockitoBean
    private JwtTokenService jwtTokenService;

    @MockitoBean
    private AuthProperties authProperties;

    @MockitoBean
    private FoodCatalog foodCatalog;

    @MockitoBean
    private FoodSearchPreferenceCache preferenceCache;

    @MockitoBean
    private FoodSearchDuplicateCache duplicateCache;

    @MockitoBean
    private AppleTokenRevocationService appleTokenRevocationService;

    @DisplayName("회원 탈퇴는 토큰을 폐기하고 모든 회원 연관 데이터를 삭제한다")
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void deleteAccountRevokesRefreshTokenAndDeletesMemberData(boolean externalGoogleDeletion) {
        MemberProfile member = memberProfileRepository.saveAndFlush(MemberProfile.create(
                "google",
                "account-deletion-integration",
                "M",
                1990
        ));
        member.updateRecommendationPreferences(Set.of("KR"), Set.of("RICE"));
        consentRepository.saveAndFlush(MemberHistoryUsageConsent.consented(
                member.getId(),
                "privacy-v1",
                AGREED_AT
        ));
        ConsentDocument document = consentDocumentRepository.saveAndFlush(
                ConsentDocument.create(
                        ConsentType.SERVICE_TERMS,
                        "terms-deletion-" + externalGoogleDeletion,
                        "서비스 이용약관",
                        true,
                        AGREED_AT.minusSeconds(60),
                        "https://meochuri.xyz/terms/deletion-v1",
                        "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                        AGREED_AT.minusSeconds(60)
                )
        );
        memberConsentRepository.saveAndFlush(MemberConsent.record(
                member,
                document,
                MemberConsentDecision.AGREED,
                AGREED_AT
        ));
        refreshTokenRepository.saveAndFlush(MemberRefreshToken.create(
                member,
                (externalGoogleDeletion ? "a" : "b").repeat(64),
                UUID.randomUUID(),
                "device-1",
                "ios",
                AGREED_AT.minusSeconds(60),
                AGREED_AT.plusSeconds(3600)
        ));
        likedFoodRepository.saveAndFlush(LikedFood.create(member.getId(), 1L));
        persistSearchData(member.getId());
        entityManager.flush();

        if (externalGoogleDeletion) {
            memberService.deleteGoogleAccount("account-deletion-integration");
        } else {
            memberService.deleteAccount(member.getId());
        }
        TestTransaction.flagForCommit();
        TestTransaction.end();
        TestTransaction.start();

        assertThat(consentRepository.findById(member.getId())).isEmpty();
        assertThat(memberConsentRepository
                .findAllByMemberIdOrderByDecidedAtAscIdAsc(member.getId()))
                .isEmpty();
        assertThat(likedFoodRepository.findByMemberIdOrderByCreatedAtDesc(member.getId())).isEmpty();
        assertThat(count("FoodRecommendationExposureEvent", member.getId())).isZero();
        assertThat(count("FoodSelectionEvent", member.getId())).isZero();
        assertThat(count("FoodSearchPreferenceAggregate", member.getId())).isZero();
        assertThat(count("FoodSearchSession", member.getId())).isZero();

        List<MemberRefreshToken> refreshTokens = refreshTokenRepository.findAllByMemberId(member.getId());
        assertThat(refreshTokens).hasSize(1).allSatisfy(token -> {
            assertThat(token.getRevocationReason()).isEqualTo(RefreshTokenRevocationReason.ACCOUNT_DELETED);
            assertThat(token.getRevokedAt()).isEqualTo(AGREED_AT);
            assertThat(token.isUsableAt(AGREED_AT)).isFalse();
        });

        MemberProfile tombstone = memberProfileRepository.findById(member.getId()).orElseThrow();
        assertThat(tombstone.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(tombstone.getSsoProvider()).isNull();
        assertThat(tombstone.getSsoExternalId()).isNull();
        assertThat(tombstone.getGender()).isNull();
        assertThat(tombstone.getBirthYear()).isNull();
        assertThat(tombstone.getRecommendationCuisineTypeCodes()).isEmpty();
        assertThat(tombstone.getRecommendationCategoryCodes()).isEmpty();
        assertThat(tombstone.getWithdrawnAt()).isEqualTo(AGREED_AT);

        MemberProfile rejoined = memberProfileRepository.saveAndFlush(MemberProfile.create(
                "google",
                "account-deletion-integration",
                null,
                null
        ));
        assertThat(rejoined.getId()).isNotEqualTo(tombstone.getId());
        assertThat(rejoined.getStatus()).isEqualTo(MemberStatus.ACTIVE);
    }

    private void persistSearchData(UUID memberId) {
        FoodSearchSession session = FoodSearchSession.create(
                memberId,
                "라멘",
                List.of("JP"),
                List.of("NOODLE"),
                List.of(),
                1,
                AGREED_AT
        );
        entityManager.persist(session);
        entityManager.persist(FoodSelectionEvent.create(
                memberId,
                UUID.randomUUID(),
                session.getId(),
                1L,
                0,
                AGREED_AT
        ));
        entityManager.persist(FoodRecommendationExposureEvent.create(
                UUID.randomUUID(),
                memberId,
                1L,
                0,
                "v1",
                AGREED_AT
        ));
        entityManager.persist(FoodSearchPreferenceAggregate.create(
                memberId,
                FoodSearchPreferenceType.FOOD,
                "1",
                BigDecimal.ONE,
                "v1",
                AGREED_AT
        ));
    }

    private long count(String entityName, UUID memberId) {
        return entityManager.getEntityManager()
                .createQuery(
                        "select count(entity) from " + entityName
                                + " entity where entity.memberId = :memberId",
                        Long.class
                )
                .setParameter("memberId", memberId)
                .getSingleResult();
    }

    @TestConfiguration
    static class Config {

        @Bean
        Clock clock() {
            return Clock.fixed(AGREED_AT, ZoneOffset.UTC);
        }
    }
}
