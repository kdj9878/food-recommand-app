package com.recommendfood.backend.searchhistory.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import com.recommendfood.common.domain.searchhistory.FoodRecommendationExposureEvent;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregate;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceType;
import com.recommendfood.common.domain.searchhistory.FoodSearchSession;
import com.recommendfood.common.domain.searchhistory.FoodSelectionEvent;

@DataJpaTest
@Import(FoodSearchHistoryDeletionRepository.class)
class FoodSearchHistoryDeletionRepositoryIntegrationTest {

    private static final Instant OCCURRED_AT =
            Instant.parse("2026-07-01T00:00:00Z");

    @Autowired
    FoodSearchHistoryDeletionRepository repository;

    @Autowired
    TestEntityManager entityManager;

    @Test
    void deletesOnlyRequestedMemberPersonalizationData() {
        UUID deletedMemberId = UUID.randomUUID();
        UUID retainedMemberId = UUID.randomUUID();
        persistLifecycle(deletedMemberId, 1L);
        persistLifecycle(retainedMemberId, 2L);
        entityManager.flush();
        entityManager.clear();

        assertThat(repository.deleteRecommendationEvents(deletedMemberId))
                .isEqualTo(1);
        assertThat(repository.deleteSelectionEvents(deletedMemberId))
                .isEqualTo(1);
        assertThat(repository.deletePreferences(deletedMemberId)).isEqualTo(1);
        assertThat(repository.deleteSessions(deletedMemberId)).isEqualTo(1);
        entityManager.flush();
        entityManager.clear();

        assertThat(count("FoodRecommendationExposureEvent", deletedMemberId))
                .isZero();
        assertThat(count("FoodSelectionEvent", deletedMemberId)).isZero();
        assertThat(count("FoodSearchPreferenceAggregate", deletedMemberId))
                .isZero();
        assertThat(count("FoodSearchSession", deletedMemberId)).isZero();
        assertThat(count("FoodRecommendationExposureEvent", retainedMemberId))
                .isEqualTo(1);
        assertThat(count("FoodSelectionEvent", retainedMemberId)).isEqualTo(1);
        assertThat(count("FoodSearchPreferenceAggregate", retainedMemberId))
                .isEqualTo(1);
        assertThat(count("FoodSearchSession", retainedMemberId)).isEqualTo(1);
    }

    private void persistLifecycle(UUID memberId, long foodId) {
        FoodSearchSession session = FoodSearchSession.create(
                memberId,
                "라멘",
                List.of("JP"),
                List.of("NOODLE"),
                List.of(),
                1,
                OCCURRED_AT
        );
        entityManager.persist(session);
        entityManager.persist(FoodSelectionEvent.create(
                memberId,
                UUID.randomUUID(),
                session.getId(),
                foodId,
                0,
                OCCURRED_AT
        ));
        entityManager.persist(FoodRecommendationExposureEvent.create(
                UUID.randomUUID(),
                memberId,
                foodId,
                0,
                "v1",
                OCCURRED_AT
        ));
        entityManager.persist(FoodSearchPreferenceAggregate.create(
                memberId,
                FoodSearchPreferenceType.FOOD,
                Long.toString(foodId),
                BigDecimal.ONE,
                "v1",
                OCCURRED_AT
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
}
