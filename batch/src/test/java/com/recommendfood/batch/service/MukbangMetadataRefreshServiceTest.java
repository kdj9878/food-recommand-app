package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.recommendfood.batch.client.YoutubeMukbangClient;
import com.recommendfood.batch.client.YoutubeVideoMetadata;
import com.recommendfood.batch.config.MukbangCollectionProperties;
import com.recommendfood.batch.repository.MukbangVideoRepository;
import com.recommendfood.common.domain.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class MukbangMetadataRefreshServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-19T00:00:00Z");
    @Mock MukbangVideoRepository videos;
    @Mock YoutubeMukbangClient youtube;

    MukbangMetadataRefreshService service(String key) {
        return new MukbangMetadataRefreshService(videos, youtube,
                new MukbangCollectionProperties(false, false, "", "", "", key, "{food} 먹방", 50, 1, 100),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    MukbangVideo row(long id, String videoId) {
        var food = Food.create("밥", "rice", "KR", "RICE", "설명", "설명", List.of("MILD"));
        ReflectionTestUtils.setField(food, "id", 1L);
        var row = MukbangVideo.create(food, videoId);
        ReflectionTestUtils.setField(row, "id", id);
        row.updateMetadata("title", "creator", NOW, 1L, 1L, "thumb", "url", NOW);
        return row;
    }

    @Test
    void refreshesExistingRowsDeduplicatesIdsAndDoesNotApprovePendingOrBlocked() {
        var first = row(1, "same");
        var second = row(2, "same");
        second.review(VideoReviewStatus.BLOCKED, "content", NOW);
        when(videos.findByIdGreaterThanAndIdLessThanEqualOrderByIdAsc(eq(0L), eq(10L), any()))
                .thenReturn(List.of(first, second));
        when(youtube.fetchMetadata("key", List.of("same"))).thenReturn(Map.of("same",
                new YoutubeVideoMetadata("same", "new", "creator", NOW, 2L, 3L, "thumb", "url",
                        YoutubeAgeRestriction.NOT_RESTRICTED)));
        when(youtube.searchVideoIds("key", "밥 먹방", 50)).thenReturn(List.of("same"));
        assertThat(service("key").refresh(0, 10)).isEqualTo(new MukbangMetadataRefreshService.Result(2, 2));
        assertThat(first.getReviewStatus()).isEqualTo(VideoReviewStatus.PENDING);
        assertThat(first.getScreeningStatus()).isEqualTo(VideoScreeningStatus.PASS);
        assertThat(first.isPublishable(NOW.minusSeconds(30 * 86400L))).isTrue();
        assertThat(second.isPublishable(NOW.minusSeconds(30 * 86400L))).isFalse();
        assertThat(first.getStrictSearchQuery()).isEqualTo("밥 먹방");
        assertThat(second.getReviewStatus()).isEqualTo(VideoReviewStatus.BLOCKED);
        assertThat(first.getSafetyCheckedAt()).isEqualTo(NOW);
        assertThat(first.getTitle()).isEqualTo("new");
        assertThat(first.getViews()).isEqualTo(3);
        verify(videos, never()).delete(any(MukbangVideo.class));
    }

    @Test
    void unavailableVideoBecomesUnknownAndUnpublishedWithoutDeletion() {
        var row = row(1, "missing");
        row.updateAgeRestriction(YoutubeAgeRestriction.NOT_RESTRICTED, NOW);
        row.review(VideoReviewStatus.APPROVED, "verified", NOW);
        when(videos.findByIdGreaterThanAndIdLessThanEqualOrderByIdAsc(anyLong(), anyLong(), any()))
                .thenReturn(List.of(row));
        when(youtube.fetchMetadata("key", List.of("missing"))).thenReturn(Map.of());
        assertThat(service("key").refresh(0, 10).count()).isEqualTo(1);
        assertThat(row.getYoutubeAgeRestriction()).isEqualTo(YoutubeAgeRestriction.UNKNOWN);
        assertThat(row.getReviewStatus()).isEqualTo(VideoReviewStatus.PENDING);
        assertThat(row.getTitle()).isEqualTo("title");
    }

    @Test
    void emptyPageMakesNoApiCallAndPreservesCursor() {
        assertThat(service("key").refresh(10, 10)).isEqualTo(new MukbangMetadataRefreshService.Result(0, 10));
        verifyNoInteractions(youtube);
    }

    @Test
    void apiFailureDoesNotMutateApproval() {
        var row = row(1, "id");
        row.updateAgeRestriction(YoutubeAgeRestriction.NOT_RESTRICTED, NOW);
        row.review(VideoReviewStatus.APPROVED, "verified", NOW);
        when(videos.findByIdGreaterThanAndIdLessThanEqualOrderByIdAsc(anyLong(), anyLong(), any()))
                .thenReturn(List.of(row));
        when(youtube.fetchMetadata(anyString(), anyList())).thenThrow(new IllegalStateException("upstream"));
        assertThatThrownBy(() -> service("key").refresh(0, 10)).hasMessage("upstream");
        assertThat(row.isPublishable()).isTrue();
    }

    @Test
    void processesOnlyFirstFoodsContiguousRowsAndDoesNotInventStrictMatch() {
        var first = row(1, "first");
        var other = row(2, "other");
        ReflectionTestUtils.setField(other.getFood(), "id", 2L);
        when(videos.findByIdGreaterThanAndIdLessThanEqualOrderByIdAsc(anyLong(), anyLong(), any()))
                .thenReturn(List.of(first, other));
        when(youtube.searchVideoIds("key", "밥 먹방", 50)).thenReturn(List.of("unrelated"));
        when(youtube.fetchMetadata("key", List.of("first"))).thenReturn(Map.of("first",
                new YoutubeVideoMetadata("first", "title", "creator", NOW, 1L, 1L, "thumb", "url",
                        YoutubeAgeRestriction.NOT_RESTRICTED)));
        assertThat(service("key").refresh(0, 10)).isEqualTo(new MukbangMetadataRefreshService.Result(1, 1));
        assertThat(first.getScreeningStatus()).isEqualTo(VideoScreeningStatus.HOLD);
        assertThat(first.getStrictSearchMatchedAt()).isNull();
        assertThat(other.getSafetyCheckedAt()).isNull();
        verify(youtube, times(1)).searchVideoIds(anyString(), anyString(), anyInt());
        verify(youtube, times(1)).fetchMetadata(anyString(), anyList());
    }

    @Test
    void searchFailureLeavesDataUntouchedAndMissingQueryTemplateFailsBeforeExternalCalls() {
        var row = row(1, "id");
        when(videos.findByIdGreaterThanAndIdLessThanEqualOrderByIdAsc(anyLong(), anyLong(), any()))
                .thenReturn(List.of(row));
        when(youtube.searchVideoIds(anyString(), anyString(), anyInt())).thenThrow(new IllegalStateException("search"));
        assertThatThrownBy(() -> service("key").refresh(0, 10)).hasMessage("search");
        assertThat(row.getSafetyCheckedAt()).isNull();
        verify(youtube, never()).fetchMetadata(anyString(), anyList());
        for (String template : new String[] {null, " "}) {
            var invalid = new MukbangMetadataRefreshService(videos, youtube,
                    new MukbangCollectionProperties(false, false, "", "", "", "key", template, 50, 1, 100),
                    Clock.fixed(NOW, ZoneOffset.UTC));
            assertThatThrownBy(() -> invalid.refresh(0, 10)).hasMessageContaining("query template");
        }
    }

    @Test
    void rejectsMissingKeyAndNegativeCursorsBeforeDatabaseAccess() {
        assertThatThrownBy(() -> service("").refresh(0, 1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service(null).refresh(0, 1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service("key").refresh(-1, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service("key").refresh(0, -1)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(youtube, videos);
    }
}
