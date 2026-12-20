package com.recommendfood.batch.client;

import static com.recommendfood.common.utils.TextUtils.isBlank;

import com.recommendfood.batch.config.MukbangCollectionProperties;
import com.recommendfood.common.domain.YoutubeAgeRestriction;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * YouTube Data API에서 먹방 동영상 식별자와 메타데이터를 조회한다.
 */
@Component
public class YoutubeMukbangClient {

    private final RestClient restClient;
    private final String youtubeWatchUrl;

    /**
     * 설정된 API 기본 URL과 동영상 시청 URL을 사용하는 클라이언트를 생성한다.
     *
     * @param properties YouTube API 및 동영상 URL 설정
     */
    @org.springframework.beans.factory.annotation.Autowired
    public YoutubeMukbangClient(MukbangCollectionProperties properties) {
        this(properties, RestClient.builder());
    }

    YoutubeMukbangClient(MukbangCollectionProperties properties, RestClient.Builder builder) {
        this.restClient = builder
                .baseUrl(properties.youtubeApiBaseUrl())
                .build();
        this.youtubeWatchUrl = properties.youtubeWatchUrl();
    }

    /**
     * 주어진 검색어(query)를 사용하여 YouTube 동영상의 ID 목록을 검색하는 메서드.
     *
     * <p>이 메서드는 YouTube API를 호출하여 검색어에 따라 일치하는 동영상의 ID를 가져온다. 결과는 관련성 기준으로
     * 정렬되며, 최대 검색 결과 수는 maxResults로 제한된다.</p>
     *
     * @param apiKey YouTube API 액세스에 필요한 API 키.
     * @param query 검색어. YouTube 동영상 검색에 사용된다.
     * @param maxResults 검색 결과에서 가져올 최대 동영상 수.
     * @return 검색된 동영상의 ID 목록. 검색 결과가 없거나, API 호출 중 오류가 발생한 경우 빈 목록을 반환한다.
     */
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
                        .queryParam("safeSearch", "strict")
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
                .filter(id -> id != null && !isBlank(id.videoId()))
                .map(SearchItemId::videoId)
                .toList();
    }

    /**
     * 지정된 동영상 ID 목록에 대해 YouTube 동영상 메타데이터를 가져오는 메서드.
     *
     * <p>이 메서드는 YouTube API를 호출하여 주어진 동영상 ID마다 필요한 메타데이터를 반환한다.
     * 제목, 채널 이름, 업로드 날짜, 좋아요 수, 조회수, 썸네일 URL, YouTube URL 등이 포함된다.</p>
     *
     * @param apiKey YouTube API 호출에 필요한 API 키.
     * @param videoIds 메타데이터를 가져올 YouTube 동영상 ID 목록.
     *                 빈 목록일 경우 빈 결과를 반환하며, 최대 50개의 ID만 처리 가능.
     * @return 각 동영상 ID에 매핑된 {@link YoutubeVideoMetadata}.
     *         결과가 없거나 API 호출 실패 시 빈 맵을 반환.
     * @throws IllegalArgumentException 동영상 ID 목록이 50개를 초과할 경우 발생.
     */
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
                        .queryParam("part", "snippet,statistics,contentDetails")
                        .queryParam("id", String.join(",", videoIds))
                        .queryParam("maxResults", videoIds.size())
                        .queryParam(
                                "fields",
                                "items(id,snippet(title,channelTitle,publishedAt,thumbnails),statistics(viewCount,likeCount),contentDetails(duration,contentRating/ytRating))"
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
                    youtubeWatchUrl + videoId,
                    ageRestriction(item.contentDetails())
            ));
        }
        return metadataById;
    }

    private static YoutubeAgeRestriction ageRestriction(VideoContentDetails details) {
        if (details == null) {
            return YoutubeAgeRestriction.UNKNOWN;
        }
        String rating = details.contentRating() == null ? null : details.contentRating().ytRating();
        if (rating == null || rating.isBlank()) {
            return YoutubeAgeRestriction.NOT_RESTRICTED;
        }
        return "ytAgeRestricted".equals(rating)
                ? YoutubeAgeRestriction.RESTRICTED : YoutubeAgeRestriction.UNKNOWN;
    }

    /**
     * 문자열 값을 Long 타입으로 파싱하는 메서드.
     *
     * <p>주어진 문자열 값이 비어 있거나 공백인 경우, null을 반환하며
     * 그렇지 않으면 Long 타입 숫자로 변환하여 반환한다.</p>
     *
     * @param value Long 타입으로 변환할 문자열 값. null 또는 비어 있는 문자열일 경우 처리하지 않는다.
     * @return 변환된 Long 값. 입력 값이 null 또는 유효하지 않을 경우 null을 반환.
     */
    private static Long parseLong(String value) {
        if (isBlank(value)) {
            return null;
        }
        return Long.parseLong(value);
    }

    /**
     * 주어진 썸네일 맵에서 우선순위에 따라 URL을 선택하여 반환하는 메서드.
     *
     * @param thumbnails 썸네일 우선순위별 URL을 포함한 맵.
     *                   키는 썸네일 타입(예: maxres, standard 등), 값은 {@link Thumbnail} 객체.
     *                   null이거나 비어 있는 경우 빈 문자열을 반환.
     * @return 선택된 썸네일의 URL. 썸네일이 없거나 유효하지 않을 경우 빈 문자열 반환.
     */
    private static String selectThumbnailUrl(Map<String, Thumbnail> thumbnails) {
        if (thumbnails == null || thumbnails.isEmpty()) {
            return "";
        }
        for (String key : List.of("maxres", "standard", "high", "medium", "default")) {
            Thumbnail thumbnail = thumbnails.get(key);
            if (thumbnail != null && !isBlank(thumbnail.url())) {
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

    private record VideoItem(String id, VideoSnippet snippet, VideoStatistics statistics,
                             VideoContentDetails contentDetails) {
    }

    private record VideoContentDetails(VideoContentRating contentRating) { }

    private record VideoContentRating(String ytRating) { }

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
