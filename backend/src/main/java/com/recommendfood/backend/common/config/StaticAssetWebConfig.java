package com.recommendfood.backend.common.config;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import lombok.RequiredArgsConstructor;

@Configuration
@RequiredArgsConstructor
@EnableConfigurationProperties(FoodImageAssetProperties.class)
class StaticAssetWebConfig implements WebMvcConfigurer {

    private final FoodImageAssetProperties properties;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler(normalizeUrlPath(properties.foodImagesUrlPath()) + "**")
                .addResourceLocations(foodImagesLocation());
    }

    private String foodImagesLocation() {
        Path directory = resolveDirectory(properties.foodImagesDirectory());
        URI uri = directory.toUri();
        return uri.toString().endsWith("/") ? uri.toString() : uri + "/";
    }

    private Path resolveDirectory(String configuredDirectory) {
        Path directory = Path.of(configuredDirectory);
        if (!directory.isAbsolute() && !Files.exists(directory)) {
            Path parentDirectory = Path.of("..").resolve(directory);
            if (Files.exists(parentDirectory)) {
                directory = parentDirectory;
            }
        }
        return directory.toAbsolutePath().normalize();
    }

    private String normalizeUrlPath(String urlPath) {
        String normalized = urlPath.startsWith("/") ? urlPath : "/" + urlPath;
        return normalized.endsWith("/") ? normalized : normalized + "/";
    }
}
