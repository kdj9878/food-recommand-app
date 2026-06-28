package com.recommendfood.backend.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.assets")
public record FoodImageAssetProperties(
        String foodImagesDirectory,
        String foodImagesUrlPath
) {
}
