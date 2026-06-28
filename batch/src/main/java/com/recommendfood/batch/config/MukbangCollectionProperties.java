package com.recommendfood.batch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "mukbang.collection")
public record MukbangCollectionProperties(
        boolean enabled,
        String cron,
        String seedFile,
        String youtubeApiKey,
        String queryTemplate,
        int videosPerFood,
        int foodLimitPerCategory,
        int quotaLimitUnits
) {
}
