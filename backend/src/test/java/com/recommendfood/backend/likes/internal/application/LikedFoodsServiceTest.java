package com.recommendfood.backend.likes.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.backend.food.FoodCatalog;
import com.recommendfood.backend.food.FoodSummary;
import com.recommendfood.backend.likes.internal.domain.LikedFood;
import com.recommendfood.backend.likes.internal.repository.LikedFoodRepository;
import com.recommendfood.backend.member.MemberDeletedEvent;

@ExtendWith(MockitoExtension.class)
class LikedFoodsServiceTest {

    private static final UUID MEMBER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Mock
    private FoodCatalog foodCatalog;

    @Mock
    private LikedFoodRepository likedFoodRepository;

    @InjectMocks
    private LikedFoodsService likedFoodsService;

    @DisplayName("좋아요 목록은 저장 순서를 유지하고 조회되지 않는 음식은 제외한다")
    @Test
    void getLikedFoodsPreservesLikedOrderAndFiltersMissingFoods() {
        given(likedFoodRepository.findByMemberIdOrderByCreatedAtDesc(MEMBER_ID))
                .willReturn(List.of(LikedFood.create(MEMBER_ID, 3L), LikedFood.create(MEMBER_ID, 1L), LikedFood.create(MEMBER_ID, 2L)));
        FoodSummary first = foodSummary(1L);
        FoodSummary third = foodSummary(3L);
        given(foodCatalog.findFoodsByIds(List.of(3L, 1L, 2L))).willReturn(List.of(first, third));

        List<FoodSummary> result = likedFoodsService.getLikedFoods(MEMBER_ID);

        assertThat(result).containsExactly(third, first);
    }

    @Test
    void japaneseLikesUsePublicCatalogAndPreserveLikedOrder() {
        var ja = com.recommendfood.common.localization.ContentLanguage.JAPANESE;
        given(likedFoodRepository.findByMemberIdOrderByCreatedAtDesc(MEMBER_ID))
                .willReturn(List.of(LikedFood.create(MEMBER_ID, 3L), LikedFood.create(MEMBER_ID, 1L)));
        var first = foodSummary(1L);
        var third = foodSummary(3L);
        given(foodCatalog.findFoodsByIds(List.of(3L, 1L), ja)).willReturn(List.of(first, third));
        assertThat(likedFoodsService.getLikedFoods(MEMBER_ID, ja)).containsExactly(third, first);
        verify(foodCatalog, never()).findFoodsByIds(any());
    }

    @DisplayName("이미 좋아요한 음식은 다시 저장하지 않는다")
    @Test
    void addLikedFoodDoesNotSaveDuplicateLike() {
        given(likedFoodRepository.existsByMemberIdAndFoodId(MEMBER_ID, 1L)).willReturn(true);

        likedFoodsService.addLikedFood(MEMBER_ID, 1L);

        verify(likedFoodRepository, never()).save(any());
    }

    @DisplayName("새 좋아요는 회원 ID와 음식 ID로 저장한다")
    @Test
    void addLikedFoodSavesNewLike() {
        given(likedFoodRepository.existsByMemberIdAndFoodId(MEMBER_ID, 1L)).willReturn(false);

        likedFoodsService.addLikedFood(MEMBER_ID, 1L);

        ArgumentCaptor<LikedFood> likedFoodCaptor = ArgumentCaptor.forClass(LikedFood.class);
        verify(likedFoodRepository).save(likedFoodCaptor.capture());
        assertThat(likedFoodCaptor.getValue().getMemberId()).isEqualTo(MEMBER_ID);
        assertThat(likedFoodCaptor.getValue().getFoodId()).isEqualTo(1L);
    }

    @DisplayName("회원 삭제 이벤트가 발생하면 해당 회원의 좋아요를 모두 삭제한다")
    @Test
    void deleteLikedFoodsDeletesAllLikesForDeletedMember() {
        likedFoodsService.deleteLikedFoods(new MemberDeletedEvent(MEMBER_ID));

        verify(likedFoodRepository).deleteByMemberId(MEMBER_ID);
    }

    @DisplayName("좋아요 삭제는 회원 ID와 음식 ID로 삭제한다")
    @Test
    void removeLikedFoodDeletesByMemberIdAndFoodId() {
        likedFoodsService.removeLikedFood(MEMBER_ID, 1L);

        verify(likedFoodRepository).deleteByMemberIdAndFoodId(MEMBER_ID, 1L);
    }

    private FoodSummary foodSummary(long id) {
        return new FoodSummary(
                id,
                "음식 " + id,
                "한식",
                "찌개",
                "설명",
                "상세 설명",
                "image",
                List.of("태그"),
                List.of(),
                null
        );
    }
}
