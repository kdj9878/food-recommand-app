package com.recommendfood.batch.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Column;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

class BatchIndexMappingTest {

    @Test
    @DisplayName("먹방 검색 결과 조회와 보존 삭제용 인덱스를 매핑한다")
    void mapsMukbangSearchResultIndexes() {
        assertIndex(
                MukbangSearchResult.class,
                "idx_mukbang_search_result_retention",
                "cuisine_type, food_name, query, result_order, id"
        );
        assertUniqueConstraint(
                MukbangSearchResult.class,
                "uk_mukbang_search_result",
                "cuisine_type",
                "food_name",
                "query",
                "video_id"
        );
    }

    @Test
    @DisplayName("요리 유형별 수집 커서 식별 컬럼을 유일하게 매핑한다")
    void mapsFoodCollectionCursorUniqueColumn() throws NoSuchFieldException {
        Field cuisineType = FoodCollectionCursor.class.getDeclaredField("cuisineType");
        Column column = cuisineType.getAnnotation(Column.class);

        assertThat(column).isNotNull();
        assertThat(column.unique()).isTrue();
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
