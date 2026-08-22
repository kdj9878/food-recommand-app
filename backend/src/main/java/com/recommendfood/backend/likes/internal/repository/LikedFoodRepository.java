package com.recommendfood.backend.likes.internal.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.backend.likes.internal.domain.LikedFood;

public interface LikedFoodRepository extends JpaRepository<LikedFood, Long> {

    /**
     * 주어진 회원 ID를 기반으로 해당 회원이 좋아요한 음식들의 목록을 생성 시점의 역순으로 조회한다.
     *
     * @param memberId 좋아요를 누른 회원의 고유 식별자
     * @return 회원이 좋아요를 누른 {@link LikedFood} 엔티티의 리스트로, 생성 시점의 역순으로 정렬되어 반환
     */
    List<LikedFood> findByMemberIdOrderByCreatedAtDesc(UUID memberId);

    /**
     * 특정 회원이 특정 음식을 좋아요 했는지 여부를 확인한다.
     *
     * @param memberId 좋아요 여부를 확인하려는 회원의 고유 식별자
     * @param foodId 좋아요 여부를 확인하려는 음식의 고유 식별자
     * @return 회원이 해당 음식을 좋아요 했으면 {@code true}, 그렇지 않으면 {@code false}
     */
    boolean existsByMemberIdAndFoodId(UUID memberId, Long foodId);

    /**
     * 특정 회원이 특정 음식에 대해 좋아요를 제거한다.
     *
     * @param memberId 좋아요를 제거하려는 회원의 고유 식별자
     * @param foodId 좋아요를 제거하려는 음식의 고유 식별자
     */
    void deleteByMemberIdAndFoodId(UUID memberId, Long foodId);

    /**
     * 특정 회원이 좋아요를 누른 모든 음식을 삭제한다.
     * <p>
     * 이 메서드는 주어진 회원 ID를 기반으로 해당 회원이 좋아요를 누른
     * 모든 {@link LikedFood} 엔티티를 데이터베이스에서 삭제한다.
     *
     * @param memberId 좋아요를 삭제할 회원의 고유 식별자
     */
    void deleteByMemberId(UUID memberId);
}
