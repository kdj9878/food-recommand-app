package com.recommendfood.batch.client;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import com.recommendfood.batch.config.MukbangCollectionProperties;
import com.recommendfood.common.domain.YoutubeAgeRestriction;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class YoutubeMukbangClientTest {
    MockRestServiceServer server;
    YoutubeMukbangClient client;

    @BeforeEach
    void setup() {
        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new YoutubeMukbangClient(new MukbangCollectionProperties(false, false, "", "https://example.invalid",
                "https://example.invalid/watch?v=", "test-key", "", 50, 1, 100), builder);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource(delimiter = '|', value = {
        "\"contentDetails\":{\"contentRating\":{\"ytRating\":\"ytAgeRestricted\"}},|RESTRICTED",
        "\"contentDetails\":{},|NOT_RESTRICTED",
        "\"contentDetails\":{\"contentRating\":{}},|NOT_RESTRICTED",
        "\"contentDetails\":{\"contentRating\":{\"ytRating\":\"futureRating\"}},|UNKNOWN",
        "\"contentDetails\":null,|UNKNOWN"
    })
    void readsRestrictionWithoutTreatingMissingDetailsAsSafe(String details, YoutubeAgeRestriction expected) {
        server.expect(queryParam("part", "snippet,statistics,contentDetails"))
                .andExpect(queryParam("fields", "items(id,snippet(title,channelTitle,publishedAt,thumbnails),statistics(viewCount,likeCount),contentDetails(duration,contentRating/ytRating))"))
                .andRespond(withSuccess("""
                    {"items":[{"id":"id",%s"snippet":{"title":"title","channelTitle":"channel",
                    "publishedAt":"2026-12-01T00:00:00Z","thumbnails":{"default":{"url":"thumb"}}},
                    "statistics":{"viewCount":"10","likeCount":"1"}}]}
                    """.formatted(details), MediaType.APPLICATION_JSON));
        var item = client.fetchMetadata("test-key", List.of("id")).get("id");
        assertThat(item.ageRestriction()).isEqualTo(expected);
        assertThat(item.title()).isEqualTo("title");
        server.verify();
    }

    @Test
    void everySearchUsesStrictWithoutDependingOnCallerOptions() {
        server.expect(queryParam("safeSearch", "strict"))
                .andExpect(queryParam("q", "rice"))
                .andRespond(withSuccess("{\"items\":[{\"id\":{\"videoId\":\"id\"}}]}", MediaType.APPLICATION_JSON));
        assertThat(client.searchVideoIds("test-key", "rice", 50)).containsExactly("id");
        server.verify();
    }

    @Test
    void emptyAndUnavailableResponsesDoNotInventSafeVideos() {
        assertThat(client.fetchMetadata("test-key", List.of())).isEmpty();
        server.expect(queryParam("id", "missing")).andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
        assertThat(client.fetchMetadata("test-key", List.of("missing"))).isEmpty();
        server.verify();
    }

    @Test
    void failurePropagatesAndMoreThanFiftyIdsIsRejected() {
        assertThatThrownBy(() -> client.fetchMetadata("test-key", java.util.Collections.nCopies(51, "id")))
                .isInstanceOf(IllegalArgumentException.class);
        server.expect(queryParam("id", "id")).andRespond(withServerError());
        assertThatThrownBy(() -> client.fetchMetadata("test-key", List.of("id")))
                .isInstanceOf(org.springframework.web.client.RestClientException.class);
    }
}
