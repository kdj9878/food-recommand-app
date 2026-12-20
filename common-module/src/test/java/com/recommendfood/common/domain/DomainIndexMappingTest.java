package com.recommendfood.common.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

class DomainIndexMappingTest {

    @Test
    @DisplayName("음식 추천 필터 조회용 복합 인덱스를 매핑한다")
    void mapsFoodRecommendationFilterIndexes() {
        assertIndex(Food.class, "idx_food_cuisine_type_id", "cuisine_type, id");
        assertIndex(Food.class, "idx_food_category_id", "category, id");
        assertIndex(
                Food.class,
                "idx_food_cuisine_type_category_id",
                "cuisine_type, category, id"
        );
    }

    @Test
    @DisplayName("음식 태그 중복 방지 제약을 매핑한다")
    void mapsFoodTagUniqueConstraint() throws NoSuchFieldException {
        Field tags = Food.class.getDeclaredField("tags");
        CollectionTable collectionTable = tags.getAnnotation(CollectionTable.class);

        assertThat(collectionTable).isNotNull();
        assertThat(Arrays.stream(collectionTable.uniqueConstraints())
                .filter(constraint -> constraint.name().equals("uk_food_tags_food_id_tag")))
                .singleElement()
                .extracting(UniqueConstraint::columnNames)
                .isEqualTo(new String[]{"food_id", "tag"});
    }

    @Test
    @DisplayName("음식별 먹방 영상 정렬 인덱스와 중복 방지 제약을 매핑한다")
    void mapsMukbangVideoIndexes() {
        assertIndex(
                MukbangVideo.class,
                "idx_mukbang_video_food_uploaded",
                "food_id, youtube_age_restriction, uploaded_at, id"
        );
        assertIndex(
                MukbangVideo.class,
                "idx_mukbang_video_food_likes",
                "food_id, youtube_age_restriction, likes, id"
        );
        assertIndex(
                MukbangVideo.class,
                "idx_mukbang_video_food_views",
                "food_id, youtube_age_restriction, views, id"
        );
        assertUniqueConstraint(
                MukbangVideo.class,
                "uk_mukbang_video_food_video_id",
                "food_id",
                "video_id"
        );
    }

    private void assertIndex(Class<?> entityType, String indexName, String columnList) {
        Table table = entityType.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes())
                .filter(index -> index.name().equals(indexName)))
                .singleElement()
                .extracting(Index::columnList)
                .isEqualTo(columnList);
    }

    private void assertUniqueConstraint(
            Class<?> entityType,
            String constraintName,
            String... columnNames
    ) {
        Table table = entityType.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.uniqueConstraints())
                .filter(constraint -> constraint.name().equals(constraintName)))
                .singleElement()
                .extracting(UniqueConstraint::columnNames)
                .isEqualTo(columnNames);
    }
}
