package com.recommendfood.backend.common.version;

import java.net.URI;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 플랫폼별 공개 버전 정책. 잘못된 활성 정책은 기동 시 거부한다. */
@ConfigurationProperties("app.version-policy")
public record AppVersionPolicyProperties(PlatformPolicy ios, PlatformPolicy android, List<String> protectedPaths) {
    public AppVersionPolicyProperties {
        ios = ios == null ? new PlatformPolicy(false, false, null, null, null) : ios;
        android = android == null ? new PlatformPolicy(false, false, null, null, null) : android;
        if (ios.enabled() && !"apps.apple.com".equals(ios.storeUrl().getHost())) {
            throw new IllegalArgumentException("iOS policy requires an App Store URL.");
        }
        if (android.enabled() && !"play.google.com".equals(android.storeUrl().getHost())) {
            throw new IllegalArgumentException("Android policy requires a Google Play URL.");
        }
        protectedPaths = protectedPaths == null ? List.of("/api/**") : List.copyOf(protectedPaths);
        if (protectedPaths.stream().anyMatch(path -> path == null || !path.startsWith("/api/"))) {
            throw new IllegalArgumentException("Protected app paths must start with /api/.");
        }
    }

    /**
     * 지원 플랫폼의 정책을 조회한다.
     * @param platform 소문자 ios 또는 android
     * @return 플랫폼별 정책
     * @throws IllegalArgumentException 지원하지 않는 플랫폼
     */
    public PlatformPolicy policy(String platform) {
        if ("ios".equals(platform)) return ios;
        if ("android".equals(platform)) return android;
        throw new IllegalArgumentException("Supported platforms are ios and android.");
    }

    /** 하나 이상의 플랫폼에서 서버 API 차단을 활성화했는지 여부. */
    public boolean enforcementEnabled() {
        return ios.enforceApiVersion() || android.enforceApiVersion();
    }

    /** 공개 버전, 최소 지원 버전과 스토어 주소로 구성되는 플랫폼 정책. */
    public record PlatformPolicy(boolean enabled, boolean enforceApiVersion, String latestVersion,
                                 String minimumSupportedVersion, URI storeUrl) {
        public PlatformPolicy {
            if (enforceApiVersion && !enabled) {
                throw new IllegalArgumentException("API version enforcement requires an enabled policy.");
            }
            if (enabled) {
                if (AppVersion.parse(minimumSupportedVersion).compareTo(AppVersion.parse(latestVersion)) > 0) {
                    throw new IllegalArgumentException("Minimum supported version must not exceed latest version.");
                }
                if (storeUrl == null || !"https".equals(storeUrl.getScheme()) || storeUrl.getUserInfo() != null
                        || storeUrl.getHost() == null
                        || !List.of("apps.apple.com", "play.google.com").contains(storeUrl.getHost())) {
                    throw new IllegalArgumentException("A public HTTPS store URL is required.");
                }
            }
        }
    }
}
