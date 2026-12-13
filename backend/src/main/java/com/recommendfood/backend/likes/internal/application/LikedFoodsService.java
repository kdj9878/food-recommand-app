package com.recommendfood.backend.likes.internal.application;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.recommendfood.backend.food.FoodCatalog;
import com.recommendfood.backend.food.FoodSummary;
import com.recommendfood.common.localization.ContentLanguage;
import com.recommendfood.backend.likes.internal.domain.LikedFood;
import com.recommendfood.backend.likes.internal.repository.LikedFoodRepository;
import com.recommendfood.backend.member.MemberDeletedEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class LikedFoodsService {

    private final FoodCatalog foodCatalog;
    private final LikedFoodRepository likedFoodRepository;

    /**
     * 사용자가 좋아요를 누른 음식 목록을 조회한다.
     * <p>
     * 이 메서드는 주어진 회원 ID를 이용하여 회원이 좋아요를 누른 음식 ID를 조회하고,
     * 해당 ID 리스트를 기반으로 음식 정보를 검색하여 반환한다.
     * 반환된 데이터는 좋아요 추가 시점의 순서를 유지한다.
     *
     * @param memberId 음식을 좋아요한 회원의 고유 식별자
     * @return 사용자가 좋아요를 누른 음식들의 정보를 담고 있는 {@link FoodSummary} 리스트
     */
    @Transactional(readOnly = true)
    public List<FoodSummary> getLikedFoods(UUID memberId) {
        return getLikedFoods(memberId, ContentLanguage.KOREAN);
    }

    /**
     * 최근 좋아요 순서를 유지한 요청 언어의 음식 목록을 조회한다.
     *
     * @param memberId 좋아요 목록의 회원 ID
     * @param language 표시 언어. 일본어 이외의 값과 null은 기존 한국어 처리 사용
     * @return 좋아요 순서의 음식 정보. 삭제된 음식은 제외
     * @throws com.recommendfood.backend.common.localization.ContentLanguageUnavailableException
     *         필요한 일본어 핵심 검수본이 없는 경우
     */
    @Transactional(readOnly = true)
    public List<FoodSummary> getLikedFoods(UUID memberId, ContentLanguage language) {
        List<Long> likedFoodIds = likedFoodRepository.findByMemberIdOrderByCreatedAtDesc(memberId).stream()
                .map(LikedFood::getFoodId)
                .toList();
        List<FoodSummary> summaries = language == ContentLanguage.JAPANESE
                ? foodCatalog.findFoodsByIds(likedFoodIds, language) : foodCatalog.findFoodsByIds(likedFoodIds);
        Map<Long, FoodSummary> foodsById = summaries.stream()
                .collect(Collectors.toMap(FoodSummary::id, Function.identity()));
        List<FoodSummary> likedFoods = likedFoodIds.stream()
                .map(foodsById::get)
                .filter(Objects::nonNull)
                .toList();
        if (likedFoods.size() != likedFoodIds.size()) {
            log.warn("일부 찜한 음식을 음식 목록에서 찾지 못했습니다. memberId={}, requestedCount={}, foundCount={}",
                    memberId,
                    likedFoodIds.size(),
                    likedFoods.size()
            );
        }
        return likedFoods;
    }

    /**
     * 사용자가 특정 음식을 좋아요로 추가한다.
     * <p>
     * 주어진 회원 ID와 음식 ID를 기반으로, 해당 사용자가 이미 해당 음식을 좋아요로 추가했는지 확인하고,
     * 추가하지 않았다면 좋아요 정보를 저장소에 저장한다. 이미 추가된 경우, 작업을 수행하지 않고 반환한다.
     * </p>
     *
     * @param memberId 좋아요를 추가하려는 회원의 고유 식별자
     * @param foodId 좋아요를 추가하려는 음식의 고유 식별자
     */
    @Transactional
    public void addLikedFood(UUID memberId, long foodId) {
        if (likedFoodRepository.existsByMemberIdAndFoodId(memberId, foodId)) {
            log.debug("중복된 찜 음식을 건너뛰었습니다. memberId={}, foodId={}", memberId, foodId);
            return;
        }

        likedFoodRepository.save(LikedFood.create(memberId, foodId));
        log.info("음식을 찜 목록에 추가했습니다. memberId={}, foodId={}", memberId, foodId);
    }

    /**
     * 사용자가 좋아요를 누른 음식 목록에서 특정 음식을 제거한다.
     * <p>
     * 이 메서드는 주어진 회원 ID와 음식 ID를 기반으로, 데이터베이스에서 해당 사용자의 좋아요 목록에서 특정 음식을 삭제한다.
     * </p>
     *
     * @param memberId 좋아요를 제거하려는 회원의 고유 식별자
     * @param foodId 좋아요를 제거하려는 음식의 고유 식별자
     */
    @Transactional
    public void removeLikedFood(UUID memberId, long foodId) {
        likedFoodRepository.deleteByMemberIdAndFoodId(memberId, foodId);
        log.info("음식을 찜 목록에서 제거했습니다. memberId={}, foodId={}", memberId, foodId);
    }

    /**
     * 특정 회원이 좋아요를 누른 모든 음식을 삭제한다.
     * <p>
     * {@link MemberDeletedEvent} 이벤트가 발생할 경우, 해당 회원 ID를 기반으로 좋아요 데이터를
     * 삭제한다. 삭제 작업은 트랜잭션이 커밋되기 전에 수행된다.
     * </p>
     *
     * @param event 회원 탈퇴 이벤트로, 좋아요를 삭제할 회원의 고유 식별자를 포함한다.
     */
    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    void deleteLikedFoods(MemberDeletedEvent event) {
        likedFoodRepository.deleteByMemberId(event.memberId());
        log.info("탈퇴한 회원의 찜 음식 목록을 삭제했습니다. memberId={}", event.memberId());
    }

}
