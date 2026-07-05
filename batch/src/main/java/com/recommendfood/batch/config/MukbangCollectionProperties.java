package com.recommendfood.batch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Mukbang 동영상 수집과 관련된 설정 정보를 관리하는 클래스.
 *
 * <p>이 클래스는 application configuration에서 {@code mukbang.collection}
 * prefix로 정의된 속성값들을 매핑하여 제공한다. 동영상 수집에 필요한 다양한 설정을
 * 포함하며, Batch 프로세스 및 유튜브 API 호출과 관련된 값을 관리한다.</p>
 *
 * <ul>
 *   <li>{@code enabled} - 배치 작업 활성화 여부를 나타내는 스위치 값.</li>
 *   <li>{@code runOnStartup} - 애플리케이션 기동 직후 배치 작업 실행 여부를 나타내는 스위치 값.</li>
 *   <li>{@code cron} - 배치 작업 스케줄링을 위한 Cron 표현식.</li>
 *   <li>{@code seedFile} - 토큰/시드 데이터를 저장하는 파일 경로.</li>
 *   <li>{@code recipeSeedFile} - AI 레시피 시드 데이터를 저장하는 파일 경로.</li>
 *   <li>{@code youtubeApiBaseUrl} - 유튜브 API 호출을 위한 기본 URL.</li>
 *   <li>{@code youtubeWatchUrl} - 수집된 동영상의 유튜브 Watch URL 형식.</li>
 *   <li>{@code youtubeApiKey} - 유튜브 API 호출에 사용되는 인증 API 키.</li>
 *   <li>{@code queryTemplate} - 특정 키워드 검색 시 사용할 쿼리 템플릿.</li>
 *   <li>{@code videosPerFood} - 음식 항목당 검색 및 수집할 유튜브 동영상 수.</li>
 *   <li>{@code foodLimitPerCategory} - 카테고리별로 처리할 음식 항목 제한 수.</li>
 *   <li>{@code quotaLimitUnits} - 유튜브 API 호출 시 사용 가능한 최대 쿼터 단위 수.</li>
 * </ul>
 *
 * <p>이 설정 클래스는 프로젝트에 필요한 다양한 배치 관련 동작을 유연하게
 * 구성하는 데 도움을 준다.</p>
 */
@ConfigurationProperties(prefix = "mukbang.collection")
public record MukbangCollectionProperties(
        boolean enabled,
        boolean runOnStartup,
        String cron,
        String seedFile,
        String recipeSeedFile,
        String youtubeApiBaseUrl,
        String youtubeWatchUrl,
        String youtubeApiKey,
        String queryTemplate,
        int videosPerFood,
        int foodLimitPerCategory,
        int quotaLimitUnits
) {
}
