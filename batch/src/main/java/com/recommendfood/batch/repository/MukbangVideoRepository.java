package com.recommendfood.batch.repository;

import com.recommendfood.common.domain.Food;
import com.recommendfood.common.domain.MukbangVideo;
import java.util.Optional;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 음식에 연결된 먹방 동영상을 저장하고 중복 수집 여부를 조회한다.
 */
public interface MukbangVideoRepository extends JpaRepository<MukbangVideo, Long> {

    /** 실행 시작 시 재조회 대상 상한. 실행 중 새로 수집된 행은 다음 실행에서 처리한다. */
    @Query("select coalesce(max(v.id), 0) from MukbangVideo v")
    long maximumId();

    /** ID 커서 기반 기존 영상 재조회 대상. 삭제·승인 여부와 무관하게 제한된 크기로 읽는다. */
    List<MukbangVideo> findByIdGreaterThanAndIdLessThanEqualOrderByIdAsc(long afterId, long upperId, Pageable pageable);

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
