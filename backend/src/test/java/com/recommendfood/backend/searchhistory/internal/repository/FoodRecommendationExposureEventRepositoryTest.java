package com.recommendfood.backend.searchhistory.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import com.recommendfood.common.domain.searchhistory.FoodRecommendationExposureEvent;
@DataJpaTest
class FoodRecommendationExposureEventRepositoryTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID EXPOSURE_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID SELECTION_EVENT_ID =
            UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final Instant EXPOSED_AT =
            Instant.parse("2026-07-28T12:00:00Z");

    @Autowired
    FoodRecommendationExposureEventRepository repository;

    @Autowired
    TestEntityManager entityManager;

    @DisplayName("추천 노출 순서를 저장하고 회원 소유권을 포함해 선택 대상을 조회한다")
    @Test
    void storesExposureAndFindsOwnedSelectionTarget() {
        repository.saveAll(List.of(
                event(10L, 0),
                event(20L, 1)
        ));
        entityManager.flush();
        entityManager.clear();

        assertThat(repository.findAllByExposureId(EXPOSURE_ID))
                .extracting(FoodRecommendationExposureEvent::getFoodId)
                .containsExactlyInAnyOrder(10L, 20L);
        assertThat(repository.findByExposureIdAndMemberIdAndFoodIdAndPosition(
                EXPOSURE_ID,
                MEMBER_ID,
                20L,
                1
        )).isPresent();
        assertThat(repository.findByExposureIdAndMemberIdAndFoodIdAndPosition(
                EXPOSURE_ID,
                UUID.randomUUID(),
                20L,
                1
        )).isEmpty();
    }

    @DisplayName("추천 선택 이벤트 연결 후 회원과 멱등 키로 다시 조회한다")
    @Test
    void findsPersistedSelectionByIdempotencyKey() {
        FoodRecommendationExposureEvent event = repository.save(event(10L, 0));
        event.select(SELECTION_EVENT_ID, EXPOSED_AT.plusSeconds(30));
        entityManager.flush();
        entityManager.clear();

        assertThat(repository.findByMemberIdAndSelectionEventId(
                MEMBER_ID,
                SELECTION_EVENT_ID
        ))
                .get()
                .satisfies(saved -> {
                    assertThat(saved.getExposureId()).isEqualTo(EXPOSURE_ID);
                    assertThat(saved.getSelectedAt())
                            .isEqualTo(EXPOSED_AT.plusSeconds(30));
                });
    }

    @DisplayName("같은 추천 노출에서 동일한 위치를 중복 저장할 수 없다")
    @Test
    void enforcesExposurePositionUniqueness() {
        repository.saveAndFlush(event(10L, 0));

        assertThatThrownBy(() -> repository.saveAndFlush(event(20L, 0)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @DisplayName("같은 회원의 추천 선택 이벤트 ID를 중복 연결할 수 없다")
    @Test
    void enforcesMemberSelectionEventUniqueness() {
        FoodRecommendationExposureEvent first = event(10L, 0);
        first.select(SELECTION_EVENT_ID, EXPOSED_AT.plusSeconds(10));
        repository.saveAndFlush(first);

        FoodRecommendationExposureEvent second = event(20L, 1);
        second.select(SELECTION_EVENT_ID, EXPOSED_AT.plusSeconds(20));

        assertThatThrownBy(() -> repository.saveAndFlush(second))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private FoodRecommendationExposureEvent event(long foodId, int position) {
        return FoodRecommendationExposureEvent.create(
                EXPOSURE_ID,
                MEMBER_ID,
                foodId,
                position,
                "v2",
                EXPOSED_AT
        );
    }
}
