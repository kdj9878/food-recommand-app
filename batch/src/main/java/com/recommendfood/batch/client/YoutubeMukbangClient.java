package com.recommendfood.batch.client;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

@Component
public class YoutubeMukbangClient {

    private static final String YOUTUBE_API_BASE_URL = "https://www.googleapis.com/youtube/v3";
    private static final String YOUTUBE_WATCH_URL = "https://www.youtube.com/watch?v=";

    private final RestClient restClient = RestClient.builder()
            .baseUrl(YOUTUBE_API_BASE_URL)
            .build();

    public List<String> searchVideoIds(String apiKey, String query, int maxResults) {
        SearchResponse response = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/search")
                        .queryParam("part", "id")
                        .queryParam("type", "video")
                        .queryParam("q", query)
                        .queryParam("maxResults", maxResults)
                        .queryParam("order", "relevance")
                        .queryParam("regionCode", "KR")
                        .queryParam("relevanceLanguage", "ko")
                        .queryParam("safeSearch", "none")
                        .queryParam("fields", "items(id/videoId)")
                        .queryParam("key", apiKey)
                        .build())
                .retrieve()
                .body(SearchResponse.class);

        if (response == null || response.items() == null) {
            return List.of();
        }

        return response.items().stream()
                .map(SearchItem::id)
                .filter(id -> id != null && StringUtils.hasText(id.videoId()))
                .map(SearchItemId::videoId)
                .toList();
    }

    public Map<String, YoutubeVideoMetadata> fetchMetadata(String apiKey, List<String> videoIds) {
        if (videoIds.isEmpty()) {
            return Map.of();
        }
        if (videoIds.size() > 50) {
            throw new IllegalArgumentException("videos.list can fetch at most 50 IDs at once.");
        }

        VideosResponse response = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/videos")
                        .queryParam("part", "snippet,statistics")
                        .queryParam("id", String.join(",", videoIds))
                        .queryParam("maxResults", videoIds.size())
                        .queryParam(
                                "fields",
                                "items(id,snippet(title,channelTitle,publishedAt,thumbnails),statistics(viewCount,likeCount))"
                        )
                        .queryParam("key", apiKey)
                        .build())
                .retrieve()
                .body(VideosResponse.class);

        if (response == null || response.items() == null) {
            return Map.of();
        }

        Map<String, YoutubeVideoMetadata> metadataById = new HashMap<>();
        for (VideoItem item : response.items()) {
            String videoId = item.id();
            VideoSnippet snippet = item.snippet();
            VideoStatistics statistics = item.statistics();
            metadataById.put(videoId, new YoutubeVideoMetadata(
                    videoId,
                    snippet.title(),
                    snippet.channelTitle(),
                    Instant.parse(snippet.publishedAt()),
                    parseLong(statistics == null ? null : statistics.likeCount()),
                    parseLong(statistics == null ? null : statistics.viewCount()),
                    selectThumbnailUrl(snippet.thumbnails()),
                    YOUTUBE_WATCH_URL + videoId
            ));
        }
        return metadataById;
    }

    private static Long parseLong(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return Long.parseLong(value);
    }

    private static String selectThumbnailUrl(Map<String, Thumbnail> thumbnails) {
        if (thumbnails == null || thumbnails.isEmpty()) {
            return "";
        }
        for (String key : List.of("maxres", "standard", "high", "medium", "default")) {
            Thumbnail thumbnail = thumbnails.get(key);
            if (thumbnail != null && StringUtils.hasText(thumbnail.url())) {
                return thumbnail.url();
            }
        }
        return "";
    }

    private record SearchResponse(List<SearchItem> items) {
    }

    private record SearchItem(SearchItemId id) {
    }

    private record SearchItemId(String videoId) {
    }

    private record VideosResponse(List<VideoItem> items) {
    }

    private record VideoItem(String id, VideoSnippet snippet, VideoStatistics statistics) {
    }

    private record VideoSnippet(
            String title,
            String channelTitle,
            String publishedAt,
            Map<String, Thumbnail> thumbnails
    ) {
    }

    private record VideoStatistics(String viewCount, String likeCount) {
    }

    private record Thumbnail(String url) {
    }
}
