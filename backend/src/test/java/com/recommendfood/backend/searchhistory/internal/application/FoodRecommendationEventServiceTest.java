package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.ArgumentMatchers.any;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.backend.searchhistory.internal.repository.FoodRecommendationExposureEventRepository;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationExposureEvent;
import com.recommendfood.backend.member.HistoryUsageConsentReader;

@ExtendWith(MockitoExtension.class)
class FoodRecommendationEventServiceTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID EXPOSURE_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID EVENT_ID =
            UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final Instant NOW = Instant.parse("2026-07-28T12:00:00Z");

    @Mock
    FoodRecommendationExposureEventRepository repository;

    @Mock
    HistoryUsageConsentReader consentReader;

    @Mock
    HistoryUsageConsentMetrics consentMetrics;

    @BeforeEach
    void setUp() {
        lenient().when(consentReader.hasConsentForUpdate(MEMBER_ID)).thenReturn(true);
    }

    @DisplayName("추천 음식 순서와 정책 버전을 같은 노출 ID로 저장한다")
    @Test
    void recordsRecommendationExposure() {
        var service = service();

        UUID exposureId = service.recordExposure(MEMBER_ID, List.of(10L, 20L)).orElseThrow();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<FoodRecommendationExposureEvent>> captor =
                ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(captor.capture());
        assertThat(captor.getValue())
                .extracting(
                        FoodRecommendationExposureEvent::getExposureId,
                        FoodRecommendationExposureEvent::getFoodId,
                        FoodRecommendationExposureEvent::getPosition,
                        FoodRecommendationExposureEvent::getPolicyVersion
                )
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(exposureId, 10L, 0, "v2"),
                        org.assertj.core.groups.Tuple.tuple(exposureId, 20L, 1, "v2")
                );
    }

    @DisplayName("미동의 회원의 추천 노출은 저장하지 않는다")
    @Test
    void doesNotRecordExposureWithoutConsent() {
        given(consentReader.hasConsentForUpdate(MEMBER_ID)).willReturn(false);

        Optional<UUID> exposureId = service().recordExposure(MEMBER_ID, List.of(10L));

        assertThat(exposureId).isEmpty();
        verify(repository, never()).saveAll(any());
        verify(consentMetrics).recordBlockedEvent(
                HistoryUsageConsentMetrics.BlockedEventType.RECOMMENDATION_EXPOSURE
        );
    }

    @DisplayName("노출된 추천 음식에 선택 이벤트를 연결한다")
    @Test
    void recordsRecommendationSelection() {
        FoodRecommendationExposureEvent event = exposureEvent();
        given(repository.findByMemberIdAndSelectionEventId(MEMBER_ID, EVENT_ID))
                .willReturn(Optional.empty());
        given(repository.findByExposureIdAndMemberIdAndFoodIdAndPosition(
                EXPOSURE_ID,
                MEMBER_ID,
                10L,
                0
        )).willReturn(Optional.of(event));

        var result = service().recordSelection(
                MEMBER_ID,
                EXPOSURE_ID,
                EVENT_ID,
                10L,
                0
        );

        assertThat(result.duplicate()).isFalse();
        assertThat(result.eventId()).isEqualTo(EVENT_ID);
        assertThat(result.occurredAt()).isEqualTo(NOW);
    }

    @DisplayName("같은 추천 선택 이벤트 재시도는 기존 결과를 반환한다")
    @Test
    void returnsDuplicateSelection() {
        FoodRecommendationExposureEvent event = exposureEvent();
        event.select(EVENT_ID, NOW.minusSeconds(10));
        given(repository.findByMemberIdAndSelectionEventId(MEMBER_ID, EVENT_ID))
                .willReturn(Optional.of(event));

        var result = service().recordSelection(
                MEMBER_ID,
                EXPOSURE_ID,
                EVENT_ID,
                10L,
                0
        );

        assertThat(result.duplicate()).isTrue();
        assertThat(result.occurredAt()).isEqualTo(NOW.minusSeconds(10));
    }

    @DisplayName("같은 이벤트 ID의 payload가 다르면 거부한다")
    @ParameterizedTest
    @CsvSource({
            "22222222-2222-2222-2222-222222222222, 20, 0",
            "22222222-2222-2222-2222-222222222222, 10, 1",
            "44444444-4444-4444-4444-444444444444, 10, 0"
    })
    void rejectsReusedEventIdWithDifferentPayload(UUID exposureId, long foodId, int position) {
        FoodRecommendationExposureEvent event = exposureEvent();
        event.select(EVENT_ID, NOW.minusSeconds(10));
        given(repository.findByMemberIdAndSelectionEventId(MEMBER_ID, EVENT_ID))
                .willReturn(Optional.of(event));

        assertThatThrownBy(() -> service().recordSelection(
                MEMBER_ID,
                exposureId,
                EVENT_ID,
                foodId,
                position
        ))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @DisplayName("회원이 소유한 추천 노출이 없으면 선택 기록을 거부한다")
    @Test
    void rejectsMissingOrUnownedExposure() {
        given(repository.findByMemberIdAndSelectionEventId(MEMBER_ID, EVENT_ID))
                .willReturn(Optional.empty());
        given(repository.findByExposureIdAndMemberIdAndFoodIdAndPosition(EXPOSURE_ID, MEMBER_ID, 10L, 0))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> service().recordSelection(MEMBER_ID, EXPOSURE_ID, EVENT_ID, 10L, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("추천 노출 이벤트를 찾을 수 없습니다.");
    }

    @DisplayName("미동의 회원의 추천 선택은 노출 저장소를 조회하지 않는다")
    @Test
    void doesNotRecordRecommendationSelectionWithoutConsent() {
        given(consentReader.hasConsentForUpdate(MEMBER_ID)).willReturn(false);

        var result = service().recordSelection(
                MEMBER_ID,
                EXPOSURE_ID,
                EVENT_ID,
                10L,
                0
        );

        assertThat(result.recorded()).isFalse();
        assertThat(result.eventId()).isEqualTo(EVENT_ID);
        assertThat(result.occurredAt()).isNull();
        verify(repository, never()).findByMemberIdAndSelectionEventId(any(), any());
        verify(consentMetrics).recordBlockedEvent(
                HistoryUsageConsentMetrics.BlockedEventType.RECOMMENDATION_SELECTION
        );
    }

    private FoodRecommendationEventService service() {
        return new FoodRecommendationEventService(
                repository,
                new FoodSearchPreferencePolicyProperties("v2"),
                Clock.fixed(NOW, ZoneOffset.UTC),
                consentReader,
                consentMetrics
        );
    }

    private FoodRecommendationExposureEvent exposureEvent() {
        return FoodRecommendationExposureEvent.create(
                EXPOSURE_ID,
                MEMBER_ID,
                10L,
                0,
                "v2",
                NOW.minusSeconds(30)
        );
    }
}
