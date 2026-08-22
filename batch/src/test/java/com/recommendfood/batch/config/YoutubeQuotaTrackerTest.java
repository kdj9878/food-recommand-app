package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class YoutubeQuotaTrackerTest {

    @Test

    @DisplayName("제한 내에서 쿼터를 사용할 수 있다")
    void spendWithinLimit() {
        YoutubeQuotaTracker tracker = new YoutubeQuotaTracker(101);

        assertThat(tracker.canSpend(YoutubeQuotaTracker.SEARCH_LIST_COST)).isTrue();

        tracker.spend(YoutubeQuotaTracker.SEARCH_LIST_COST);
        tracker.spend(YoutubeQuotaTracker.VIDEOS_LIST_COST);

        assertThat(tracker.usedUnits()).isEqualTo(101);
        assertThat(tracker.canSpend(YoutubeQuotaTracker.VIDEOS_LIST_COST)).isFalse();
    }

    @Test

    @DisplayName("제한을 초과하면 예외가 발생한다")
    void spendOverLimitThrowsException() {
        YoutubeQuotaTracker tracker = new YoutubeQuotaTracker(1);

        tracker.spend(1);

        assertThatThrownBy(() -> tracker.spend(1))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("YouTube quota limit exceeded. limit=1, used=1");
    }
}
