package com.recommendfood.common.domain.searchhistory;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

class SearchHistoryIndexMappingTest {

    @Test
    void mapsSearchSessionAggregationIndex() {
        assertIndex(
                FoodSearchSession.class,
                "idx_food_search_session_member_searched",
                "member_id, searched_at, id"
        );
        assertUniqueConstraint(
                FoodSearchSession.class,
                "uk_food_search_session_id_member",
                "id",
                "member_id"
        );
    }

    @Test
    void mapsSelectionRecentFoodIndex() {
        assertIndex(
                FoodSelectionEvent.class,
                "idx_food_selection_event_member_food_occurred",
                "member_id, food_id, occurred_at, id"
        );
        assertIndex(
                FoodSelectionEvent.class,
                "idx_food_selection_event_member_occurred",
                "member_id, occurred_at, id"
        );
        assertIndex(
                FoodSelectionEvent.class,
                "idx_food_selection_event_session_member",
                "search_session_id, member_id"
        );
    }

    @Test
    void mapsRecommendationAggregationAndRetentionIndexes() {
        assertIndex(
                FoodRecommendationExposureEvent.class,
                "idx_food_recommendation_exposure_quality",
                "policy_version, exposed_at"
        );
        assertIndex(
                FoodRecommendationExposureEvent.class,
                "idx_food_recommendation_exposure_retention",
                "exposed_at, id"
        );
        assertIndex(
                FoodRecommendationExposureEvent.class,
                "idx_food_recommendation_exposure_member_food_selected",
                "member_id, food_id, selected_at"
        );
        assertIndex(
                FoodRecommendationExposureEvent.class,
                "idx_food_recommendation_exposure_member_selected",
                "member_id, selected_at, id"
        );
    }

    @Test
    void mapsAggregationRunPolicyStatusIndex() {
        assertIndex(
                FoodSearchPreferenceAggregationRun.class,
                "idx_food_search_preference_aggregation_run_policy_status",
                "policy_version, status, calculated_at"
        );
    }

    private void assertIndex(
            Class<?> entityType,
            String indexName,
            String columnList
    ) {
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
