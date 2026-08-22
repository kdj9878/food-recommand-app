package com.recommendfood.batch.repository;

import com.recommendfood.common.domain.Food;
import com.recommendfood.common.domain.MukbangVideo;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 음식에 연결된 먹방 동영상을 저장하고 중복 수집 여부를 조회한다.
 */
public interface MukbangVideoRepository extends JpaRepository<MukbangVideo, Long> {

    /**
     * 주어진 음식과 비디오 ID에 해당하는 먹방 비디오를 조회하는 메서드.
     *
     * <p>이 메서드는 데이터베이스에서 특정 {@code Food} 엔티티와 비디오 ID에
     * 일치하는 {@code MukbangVideo}를 검색하며, 결과가 없을 경우 빈 {@code Optional}을 반환한다.</p>
     *
     * @param food 검색하려는 {@code Food} 객체. 해당 음식 정보를 포함한다.
     * @param videoId 검색하려는 비디오의 고유 식별자. 예: "abc123".
     * @return 조건에 일치하는 {@code MukbangVideo}를 감싸는 {@code Optional} 객체.
     *         조건과 맞는 결과가 없으면 빈 {@code Optional}을 반환.
     */
    Optional<MukbangVideo> findByFoodAndVideoId(Food food, String videoId);
}
