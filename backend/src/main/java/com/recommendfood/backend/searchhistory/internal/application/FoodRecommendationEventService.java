package com.recommendfood.backend.searchhistory.internal.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.Optional;
import java.util.stream.IntStream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.searchhistory.FoodRecommendationEventRecorder;
import com.recommendfood.backend.member.HistoryUsageConsentReader;
import com.recommendfood.backend.searchhistory.internal.repository.FoodRecommendationExposureEventRepository;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationExposureEvent;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationType;

/**
 * 개인화 추천 노출과 해당 추천의 선택을 저장한다.
 */
@Service
public class FoodRecommendationEventService
        implements FoodRecommendationEventRecorder {

    private final FoodRecommendationExposureEventRepository repository;
    private final FoodSearchPreferencePolicyProperties policyProperties;
    private final Clock clock;
    private final HistoryUsageConsentReader consentReader;
    private final HistoryUsageConsentMetrics consentMetrics;

    /**
     * 추천 품질 이벤트 서비스를 생성한다.
     *
     * @param repository 추천 노출·선택 이벤트 저장소
     * @param policyProperties 추천 점수 정책 설정
     * @param clock 서버 발생 시각을 제공하는 시계
     * @param consentReader 회원의 현재 이력 활용 동의 조회 계약
     * @param consentMetrics 동의 기반 이벤트 차단 지표 기록기
     */
    public FoodRecommendationEventService(
            FoodRecommendationExposureEventRepository repository,
            FoodSearchPreferencePolicyProperties policyProperties,
            Clock clock,
            HistoryUsageConsentReader consentReader,
            HistoryUsageConsentMetrics consentMetrics
    ) {
        this.repository = repository;
        this.policyProperties = policyProperties;
        this.clock = clock;
        this.consentReader = consentReader;
        this.consentMetrics = consentMetrics;
    }

    /**
     * 추천 결과의 음식과 노출 순서를 하나의 노출 ID로 저장한다.
     */
    @Override
    @Transactional
    public Optional<UUID> recordExposure(UUID memberId, List<Long> foodIds) {
        if (!consentReader.hasConsent(memberId)) {
            consentMetrics.recordBlockedEvent(
                    HistoryUsageConsentMetrics.BlockedEventType.RECOMMENDATION_EXPOSURE
            );
            return Optional.empty();
        }
        UUID exposureId = UUID.randomUUID();
        Instant exposedAt = Instant.now(clock);
        repository.saveAll(IntStream.range(0, foodIds.size())
                .mapToObj(position -> FoodRecommendationExposureEvent.create(
                        exposureId,
                        memberId,
                        foodIds.get(position),
                        position,
                        policyProperties.version(),
                        FoodRecommendationType.PERSONALIZED,
                        exposedAt
                ))
                .toList());
        return Optional.of(exposureId);
    }

    /**
     * 추천 노출 음식에 멱등 선택 이벤트를 연결한다.
     */
    @Transactional
    public FoodRecommendationSelectionRecordResult recordSelection(
            UUID memberId,
            UUID exposureId,
            UUID eventId,
            long foodId,
            int position
    ) {
        if (!consentReader.hasConsent(memberId)) {
            consentMetrics.recordBlockedEvent(
                    HistoryUsageConsentMetrics.BlockedEventType.RECOMMENDATION_SELECTION
            );
            return FoodRecommendationSelectionRecordResult.notRecorded(eventId);
        }
        var duplicate = repository.findByMemberIdAndSelectionEventId(
                memberId,
                eventId
        );
        if (duplicate.isPresent()) {
            FoodRecommendationExposureEvent existing = duplicate.get();
            if (!existing.getExposureId().equals(exposureId)
                    || existing.getFoodId() != foodId
                    || existing.getPosition() != position) {
                throw new IllegalArgumentException(
                        "같은 이벤트 ID가 다른 추천 선택 요청에 사용되었습니다."
                );
            }
            return result(existing, true);
        }
        FoodRecommendationExposureEvent event = repository
                .findByExposureIdAndMemberIdAndFoodIdAndPosition(
                        exposureId,
                        memberId,
                        foodId,
                        position
                )
                .orElseThrow(() -> new IllegalArgumentException(
                        "추천 노출 이벤트를 찾을 수 없습니다."
                ));
        event.select(eventId, Instant.now(clock));
        return result(event, false);
    }

    private FoodRecommendationSelectionRecordResult result(
            FoodRecommendationExposureEvent event,
            boolean duplicate
    ) {
        return new FoodRecommendationSelectionRecordResult(
                event.getSelectionEventId(),
                duplicate,
                event.getSelectedAt()
        );
    }
}
