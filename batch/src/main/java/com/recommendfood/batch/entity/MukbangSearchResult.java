package com.recommendfood.batch.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(
        name = "mukbang_search_results",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_mukbang_search_result",
                columnNames = {"category", "food_name", "query", "video_id"}
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MukbangSearchResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String category;

    @Column(name = "food_name", nullable = false, length = 100)
    private String foodName;

    @Column(nullable = false, length = 200)
    private String query;

    @Column(name = "video_id", nullable = false, length = 30)
    private String videoId;

    @Column(name = "result_order", nullable = false)
    private int resultOrder;

    private MukbangSearchResult(String category, String foodName, String query, String videoId, int resultOrder) {
        this.category = category;
        this.foodName = foodName;
        this.query = query;
        this.videoId = videoId;
        this.resultOrder = resultOrder;
    }

    public static MukbangSearchResult create(String category, String foodName, String query, String videoId, int resultOrder) {
        return new MukbangSearchResult(category, foodName, query, videoId, resultOrder);
    }

    public void updateOrder(int resultOrder) {
        this.resultOrder = resultOrder;
    }
}
