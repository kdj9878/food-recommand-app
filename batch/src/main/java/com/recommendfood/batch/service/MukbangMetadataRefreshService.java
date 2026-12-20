package com.recommendfood.batch.service;

import com.recommendfood.batch.client.YoutubeMukbangClient;
import com.recommendfood.batch.config.MukbangCollectionProperties;
import com.recommendfood.batch.repository.MukbangVideoRepository;
import com.recommendfood.common.domain.YoutubeAgeRestriction;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 기존 영상의 strict 검색·연령 제한 재확인. 음식 하나당 최대 50행을 자동 선별한다. */
@Service
public class MukbangMetadataRefreshService {
    private final MukbangVideoRepository videos;
    private final YoutubeMukbangClient youtube;
    private final MukbangCollectionProperties properties;
    private final Clock clock;

    @Autowired
    public MukbangMetadataRefreshService(MukbangVideoRepository videos, YoutubeMukbangClient youtube,
                                        MukbangCollectionProperties properties) {
        this(videos, youtube, properties, Clock.systemUTC());
    }

    MukbangMetadataRefreshService(MukbangVideoRepository videos, YoutubeMukbangClient youtube,
                                 MukbangCollectionProperties properties, Clock clock) {
        this.videos = videos;
        this.youtube = youtube;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * ID 범위 내 동일 음식의 연속 최대 50행 갱신. API 오류는 전파하여 트랜잭션·커서를 롤백한다.
     * 응답에서 빠진 영상은 삭제하지 않고 UNKNOWN으로 전환하여 기존 승인을 취소한다.
     * strict 검색 1회·상세 조회 1회로 요청 비용을 제한하며 검색 미발견을 위험 판정으로 사용하지 않는다.
     *
     * @param afterId 직전 커서, 제외
     * @param upperId 실행 시작 시 ID 상한, 포함
     * @return 처리 행 수와 마지막 ID. 빈 결과이면 입력 커서 유지
     */
    @Transactional
    public Result refresh(long afterId, long upperId) {
        if (afterId < 0 || upperId < 0) {
            throw new IllegalArgumentException("Video cursors must not be negative.");
        }
        if (properties.youtubeApiKey() == null || properties.youtubeApiKey().isBlank()) {
            throw new IllegalStateException("YOUTUBE_API_KEY is required for metadata refresh.");
        }
        var page = videos.findByIdGreaterThanAndIdLessThanEqualOrderByIdAsc(afterId, upperId, PageRequest.of(0, 50));
        if (page.isEmpty()) {
            return new Result(0, afterId);
        }
        var food = page.getFirst().getFood();
        var rows = page.stream().takeWhile(row -> Objects.equals(row.getFood().getId(), food.getId())).toList();
        if (properties.queryTemplate() == null || properties.queryTemplate().isBlank()) {
            throw new IllegalStateException("Mukbang query template is required for strict screening.");
        }
        String query = properties.queryTemplate().replace("{food}", food.getName())
                .replace("{category}", food.getCategory());
        Set<String> strictMatches = Set.copyOf(youtube.searchVideoIds(properties.youtubeApiKey(), query, 50));
        var matchedAt = clock.instant();
        List<String> ids = rows.stream().map(v -> v.getVideoId()).distinct().toList();
        var metadata = youtube.fetchMetadata(properties.youtubeApiKey(), ids);
        var now = clock.instant();
        for (var row : rows) {
            var item = metadata.get(row.getVideoId());
            if (item == null) {
                row.updateAgeRestriction(YoutubeAgeRestriction.UNKNOWN, now);
                continue;
            }
            row.updateMetadata(item.title(), item.creator(), item.uploadedAt(), item.likes(), item.views(),
                    item.thumbnailUrl(), item.youtubeUrl(), now);
            row.updateAgeRestriction(item.ageRestriction(), now);
            if (strictMatches.contains(row.getVideoId())) {
                row.recordStrictSearchMatch(query, matchedAt);
            }
        }
        return new Result(rows.size(), rows.getLast().getId());
    }

    /**
     * @param count 처리 행 수
     * @param lastId 재개할 ID 커서
     */
    public record Result(int count, long lastId) { }
}
