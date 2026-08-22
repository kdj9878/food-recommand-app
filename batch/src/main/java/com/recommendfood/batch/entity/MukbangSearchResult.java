package com.recommendfood.batch.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 무한 먹방 검색 결과를 나타내는 엔티티 클래스.
 *
 * <p>{@code MukbangSearchResult}는 특정 요리 유형과 음식 이름에 대한 검색 결과를
 * 저장하고 관리하기 위해 사용된다. 주로 데이터 수집 및 처리 시스템에서 활용된다.</p>
 *
 */
@Entity
@Table(
        name = "mukbang_search_results",
        indexes = @Index(
                name = "idx_mukbang_search_result_retention",
                columnList = "cuisine_type, food_name, query, result_order, id"
        ),
        uniqueConstraints = @UniqueConstraint(
                name = "uk_mukbang_search_result",
                columnNames = {"cuisine_type", "food_name", "query", "video_id"}
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MukbangSearchResult {

    /**
     * 엔티티의 고유 식별자.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 요리 유형.
     */
    @Column(name = "cuisine_type", nullable = false, length = 100)
    private String cuisineType;

    /**
     * 음식 이름.
     */
    @Column(name = "food_name", nullable = false, length = 100)
    private String foodName;

    /**
     * 검색어.
     */
    @Column(nullable = false, length = 200)
    private String query;

    /**
     * 비디오 ID.
     */
    @Column(name = "video_id", nullable = false, length = 30)
    private String videoId;

    /**
     * 검색 결과의 순서.
     */
    @Column(name = "result_order", nullable = false)
    private int resultOrder;

    /**
     * {@code MukbangSearchResult} 생성자를 정의한다.
     *
     * <p>이 생성자는 주어진 요리 유형, 음식 이름, 검색어, 비디오 ID, 검색 결과 순서를
     * 기반으로 새로운 {@code MukbangSearchResult} 객체를 초기화한다.</p>
     *
     * @param cuisineType  검색 결과의 요리 유형
     * @param foodName     검색 결과와 연관된 음식 이름
     * @param query        검색에 사용된 검색어
     * @param videoId      검색 결과에 해당하는 비디오 ID
     * @param resultOrder  검색 결과의 순서
     */
    private MukbangSearchResult(String cuisineType, String foodName, String query, String videoId, int resultOrder) {
        this.cuisineType = cuisineType;
        this.foodName = foodName;
        this.query = query;
        this.videoId = videoId;
        this.resultOrder = resultOrder;
    }

    /**
     * 새로운 {@code MukbangSearchResult} 인스턴스를 생성하는 정적 팩토리 메서드.
     *
     * <p>이 메서드는 주어진 요리 유형, 음식 이름, 검색어, 비디오 ID, 검색 결과 순서를 기반으로
     * {@code MukbangSearchResult} 객체를 생성한다.</p>
     *
     * @param cuisineType  검색 결과의 요리 유형
     * @param foodName     검색 결과와 연관된 음식 이름
     * @param query        검색에 사용된 검색어
     * @param videoId      검색 결과에 해당하는 비디오 ID
     * @param resultOrder  검색 결과의 순서
     * @return 생성된 {@code MukbangSearchResult} 객체
     */
    public static MukbangSearchResult create(String cuisineType, String foodName, String query, String videoId, int resultOrder) {
        return new MukbangSearchResult(cuisineType, foodName, query, videoId, resultOrder);
    }

    /**
     * 검색 결과 순서를 업데이트하는 메서드.
     *
     * <p>해당 메서드는 {@code resultOrder} 값을 업데이트하여 객체의 검색 결과 순서를
     * 변경한다. 주로 검색 결과가 병합되거나 재정렬되는 과정에서 호출된다.</p>
     *
     * @param resultOrder 새로운 검색 결과 순서
     */
    public void updateOrder(int resultOrder) {
        this.resultOrder = resultOrder;
    }
}
