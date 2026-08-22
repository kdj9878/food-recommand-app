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
                "idx_food_search_session_retention",
                "searched_at, id"
        );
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
                "idx_food_selection_event_retention",
                "occurred_at, id"
        );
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
        assertUniqueConstraint(
                FoodSelectionEvent.class,
                "uk_food_selection_event_member_event",
                "member_id",
                "event_id"
        );
    }

    @Test
    void mapsRecommendationAggregationAndRetentionIndexes() {
        assertIndex(
                FoodRecommendationExposureEvent.class,
                "idx_food_recommendation_exposure_member_time",
                "member_id, exposed_at"
        );
        assertIndex(
                FoodRecommendationExposureEvent.class,
                "idx_food_recommendation_exposure_quality",
                "policy_version, recommendation_type, exposed_at"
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
        assertUniqueConstraint(
                FoodRecommendationExposureEvent.class,
                "uk_food_recommendation_exposure_position",
                "exposure_id",
                "position"
        );
        assertUniqueConstraint(
                FoodRecommendationExposureEvent.class,
                "uk_food_recommendation_selection_member_event",
                "member_id",
                "selection_event_id"
        );
    }

    @Test
    void mapsAggregationRunPolicyStatusIndex() {
        assertIndex(
                FoodSearchPreferenceAggregationRun.class,
                "idx_food_search_preference_aggregation_run_retention",
                "status, calculated_at"
        );
        assertIndex(
                FoodSearchPreferenceAggregationRun.class,
                "idx_food_search_preference_aggregation_run_policy_status",
                "policy_version, status, calculated_at"
        );
        assertUniqueConstraint(
                FoodSearchPreferenceAggregationRun.class,
                "uk_food_search_preference_aggregation_run",
                "policy_version",
                "calculated_at"
        );
    }

    @Test
    void mapsPreferenceQualityValidationIndex() {
        assertIndex(
                FoodSearchPreferenceAggregate.class,
                "idx_food_search_preference_member_policy",
                "member_id, policy_version"
        );
        assertIndex(
                FoodSearchPreferenceAggregate.class,
                "idx_food_search_preference_policy_calculated",
                "policy_version, calculated_at, member_id"
        );
        assertUniqueConstraint(
                FoodSearchPreferenceAggregate.class,
                "uk_food_search_preference_member_condition_policy",
                "member_id",
                "preference_type",
                "preference_key",
                "policy_version"
        );
    }

    @Test
    void mapsRecommendationQualityRetentionIndex() {
        assertIndex(
                FoodRecommendationQualityAggregate.class,
                "idx_food_recommendation_quality_retention",
                "aggregation_date, policy_version, id"
        );
        assertUniqueConstraint(
                FoodRecommendationQualityAggregate.class,
                "uk_food_recommendation_quality_date_policy_type",
                "aggregation_date",
                "policy_version",
                "recommendation_type"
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
