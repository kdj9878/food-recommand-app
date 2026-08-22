package com.recommendfood.backend.searchhistory.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import com.recommendfood.common.domain.searchhistory.FoodSelectionEvent;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationExposureEvent;

@DataJpaTest
class FoodSelectionEventRepositoryTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID EVENT_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID SESSION_ID =
            UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final Instant OCCURRED_AT = Instant.parse("2026-07-27T12:00:00Z");

    @Autowired
    FoodSelectionEventRepository repository;

    @Autowired
    FoodRecommendationExposureEventRepository recommendationRepository;

    @DisplayName("회원과 클라이언트 이벤트 ID로 선택 이벤트를 조회한다")
    @Test
    void findsByMemberAndEventId() {
        FoodSelectionEvent event = event(MEMBER_ID, EVENT_ID);
        repository.saveAndFlush(event);

        assertThat(event.isNew()).isFalse();
        assertThat(repository.findByMemberIdAndEventId(MEMBER_ID, EVENT_ID))
                .contains(event);
        assertThat(repository.findByMemberIdAndEventId(UUID.randomUUID(), EVENT_ID))
                .isEmpty();
    }

    @DisplayName("같은 회원의 클라이언트 이벤트 ID는 중복 저장할 수 없다")
    @Test
    void enforcesMemberEventIdUniqueness() {
        repository.saveAndFlush(event(MEMBER_ID, EVENT_ID));

        assertThatThrownBy(() -> repository.saveAndFlush(event(MEMBER_ID, EVENT_ID)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @DisplayName("회원이 다르면 같은 클라이언트 이벤트 ID를 사용할 수 있다")
    @Test
    void allowsSameEventIdForDifferentMembers() {
        repository.saveAndFlush(event(MEMBER_ID, EVENT_ID));
        repository.saveAndFlush(event(UUID.randomUUID(), EVENT_ID));

        assertThat(repository.count()).isEqualTo(2);
    }

    @DisplayName("회원의 후보 음식별 가장 최근 선택 시각만 조회한다")
    @Test
    void findsLatestSelectionForEachCandidateFood() {
        Instant older = Instant.parse("2026-07-20T12:00:00Z");
        Instant latest = Instant.parse("2026-07-27T12:00:00Z");
        Instant anotherFood = Instant.parse("2026-07-25T12:00:00Z");
        Instant recommendationLatest = latest.plusSeconds(30);
        repository.save(event(MEMBER_ID, UUID.randomUUID(), 10L, older));
        repository.save(event(MEMBER_ID, UUID.randomUUID(), 10L, latest));
        repository.save(event(MEMBER_ID, UUID.randomUUID(), 20L, anotherFood));
        repository.save(event(MEMBER_ID, UUID.randomUUID(), 30L, latest));
        repository.save(event(UUID.randomUUID(), UUID.randomUUID(), 10L, latest.plusSeconds(60)));
        FoodRecommendationExposureEvent recommendation =
                FoodRecommendationExposureEvent.create(
                        UUID.randomUUID(),
                        MEMBER_ID,
                        10L,
                        0,
                        "v2",
                        older
                );
        recommendation.select(UUID.randomUUID(), recommendationLatest);
        recommendationRepository.save(recommendation);
        recommendationRepository.save(FoodRecommendationExposureEvent.create(
                UUID.randomUUID(),
                MEMBER_ID,
                20L,
                0,
                "v2",
                latest
        ));
        repository.flush();

        var selections = repository.findLatestSelections(MEMBER_ID, Set.of(10L, 20L));

        assertThat(selections)
                .extracting(
                        FoodRecentSelectionProjection::getFoodId,
                        selection -> ((OffsetDateTime) selection.getLastSelectedAt())
                                .toInstant()
                )
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(10L, recommendationLatest),
                        org.assertj.core.groups.Tuple.tuple(20L, anotherFood)
                );
    }

    private FoodSelectionEvent event(UUID memberId, UUID eventId) {
        return event(memberId, eventId, 10L, OCCURRED_AT);
    }

    private FoodSelectionEvent event(
            UUID memberId,
            UUID eventId,
            long foodId,
            Instant occurredAt
    ) {
        return FoodSelectionEvent.create(
                memberId,
                eventId,
                SESSION_ID,
                foodId,
                0,
                occurredAt
        );
    }
}
