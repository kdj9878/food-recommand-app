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
}
