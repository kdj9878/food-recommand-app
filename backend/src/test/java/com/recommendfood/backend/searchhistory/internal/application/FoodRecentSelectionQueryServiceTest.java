package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.backend.searchhistory.internal.repository.FoodRecentSelectionProjection;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSelectionEventRepository;

@ExtendWith(MockitoExtension.class)
class FoodRecentSelectionQueryServiceTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Mock
    FoodSelectionEventRepository repository;

    @Mock
    FoodRecentSelectionProjection first;

    @Mock
    FoodRecentSelectionProjection second;

    @DisplayName("후보 음식별 마지막 선택 시각을 한 번에 조회해 맵으로 반환한다")
    @Test
    void findsLatestSelectionsForCandidates() {
        Set<Long> foodIds = Set.of(10L, 20L, 30L);
        Instant firstSelectedAt = Instant.parse("2026-07-27T12:00:00Z");
        Instant secondSelectedAt = Instant.parse("2026-07-26T12:00:00Z");
        given(first.getFoodId()).willReturn(10L);
        given(first.getLastSelectedAt()).willReturn(firstSelectedAt);
        given(second.getFoodId()).willReturn(20L);
        given(second.getLastSelectedAt()).willReturn(secondSelectedAt);
        given(repository.findLatestSelections(MEMBER_ID, foodIds))
                .willReturn(List.of(first, second));

        Map<Long, Instant> result =
                new FoodRecentSelectionQueryService(repository)
                        .findLatestSelections(MEMBER_ID, foodIds);

        assertThat(result)
                .containsEntry(10L, firstSelectedAt)
                .containsEntry(20L, secondSelectedAt)
                .doesNotContainKey(30L);
        verify(repository).findLatestSelections(MEMBER_ID, foodIds);
    }

    @DisplayName("후보 음식이 없으면 저장소를 조회하지 않는다")
    @Test
    void skipsRepositoryForEmptyCandidates() {
        assertThat(new FoodRecentSelectionQueryService(repository)
                .findLatestSelections(MEMBER_ID, Set.of())).isEmpty();

        verifyNoInteractions(repository);
    }
}
