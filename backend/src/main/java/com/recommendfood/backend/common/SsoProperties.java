package com.recommendfood.backend.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.sso")
public record SsoProperties(String googleClientId) {}
