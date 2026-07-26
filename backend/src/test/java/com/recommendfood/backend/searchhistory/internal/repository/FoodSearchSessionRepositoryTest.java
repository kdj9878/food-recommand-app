package com.recommendfood.backend.searchhistory.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchSession;

@DataJpaTest
class FoodSearchSessionRepositoryTest {

    @Autowired
    FoodSearchSessionRepository repository;

    @DisplayName("애플리케이션에서 할당한 UUID로 신규 검색 세션을 저장한다")
    @Test
    void persistsSessionWithAssignedId() {
        UUID sessionId = UUID.randomUUID();
        FoodSearchSession session = FoodSearchSession.create(
                sessionId,
                UUID.randomUUID(),
                "라멘",
                List.of("JP"),
                List.of("NOODLE"),
                List.of("HOT"),
                5,
                Instant.parse("2026-07-25T12:00:00Z")
        );

        repository.saveAndFlush(session);

        assertThat(session.getId()).isEqualTo(sessionId);
        assertThat(session.isNew()).isFalse();
        assertThat(repository.findById(sessionId)).contains(session);
    }

    @DisplayName("회원과 조회 시작 시각에 해당하는 집계 대상만 시간순으로 조회한다")
    @Test
    void findsAggregationTargets() {
        UUID memberId = UUID.randomUUID();
        Instant cutoff = Instant.parse("2026-04-27T12:00:00Z");
        FoodSearchSession atCutoff = session(memberId, "라멘", cutoff);
        FoodSearchSession newer = session(memberId, "우동", cutoff.plusSeconds(1));
        repository.saveAllAndFlush(List.of(
                newer,
                atCutoff,
                session(memberId, "초밥", cutoff.minusSeconds(1)),
                session(UUID.randomUUID(), "파스타", cutoff.plusSeconds(2))
        ));

        assertThat(repository.findAggregationTargets(memberId, cutoff))
                .containsExactly(atCutoff, newer);
    }

    private FoodSearchSession session(UUID memberId, String query, Instant searchedAt) {
        return FoodSearchSession.create(
                memberId,
                query,
                List.of(),
                List.of(),
                List.of(),
                1,
                searchedAt
        );
    }
}
