package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.backend.searchhistory.internal.repository.FoodSelectionEventRepository;
import com.recommendfood.common.domain.searchhistory.FoodSelectionEvent;

@ExtendWith(MockitoExtension.class)
class FoodSelectionEventPersistenceTest {

    @Mock
    FoodSelectionEventRepository repository;

    @DisplayName("선택 이벤트를 즉시 flush하고 저장 결과를 반환한다")
    @Test
    void savesAndFlushesEvent() {
        FoodSelectionEvent event = FoodSelectionEvent.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                10L,
                0,
                Instant.parse("2026-07-27T12:00:00Z")
        );
        given(repository.saveAndFlush(event)).willReturn(event);

        FoodSelectionEvent saved = new FoodSelectionEventPersistence(repository).save(event);

        assertThat(saved).isSameAs(event);
        verify(repository).saveAndFlush(event);
    }
}
