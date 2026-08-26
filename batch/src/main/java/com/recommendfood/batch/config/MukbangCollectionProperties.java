package com.recommendfood.batch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 먹방 동영상 수집 배치와 YouTube API 호출 설정이다.
 *
 * @param enabled 스케줄 실행 여부
 * @param runOnStartup 애플리케이션 시작 직후 실행 여부
 * @param cron 배치 실행 cron
 * @param seedDirectory 요리 유형별 음식 시드 디렉터리 경로
 * @param foodImageDirectory 음식 이미지 파일 디렉터리 경로
 * @param youtubeApiBaseUrl YouTube API 기본 URL
 * @param youtubeWatchUrl YouTube 동영상 시청 URL 기본값
 * @param youtubeApiKey YouTube Data API 인증 키
 * @param queryTemplate 음식별 검색어를 생성하는 형식 문자열
 * @param videosPerFood 음식 하나당 수집할 최대 동영상 수
 * @param foodLimitPerCategory 요리 유형별 한 번에 처리할 최대 음식 수
 * @param quotaLimitUnits 한 번의 배치 실행에서 사용할 최대 YouTube API 할당량
 */
@ConfigurationProperties(prefix = "mukbang.collection")
public record MukbangCollectionProperties(
        boolean enabled,
        boolean runOnStartup,
        String cron,
        String seedDirectory,
        String foodImageDirectory,
        String youtubeApiBaseUrl,
        String youtubeWatchUrl,
        String youtubeApiKey,
        String queryTemplate,
        int videosPerFood,
        int foodLimitPerCategory,
        int quotaLimitUnits
) {
}
