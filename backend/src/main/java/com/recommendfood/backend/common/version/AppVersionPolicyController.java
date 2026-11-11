package com.recommendfood.backend.common.version;

import java.net.URI;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 로그인 전에도 조회 가능한 앱 공개 버전 정책 API. */
@RestController
public class AppVersionPolicyController {
    private final AppVersionPolicyProperties properties;

    public AppVersionPolicyController(AppVersionPolicyProperties properties) {
        this.properties = properties;
    }

    /**
     * 플랫폼의 최신 정책을 캐시 없이 조회한다.
     * @param platform ios 또는 android
     * @return 활성 정책은 200, 비활성 정책은 204
     */
    @GetMapping("/api/app/version-policy")
    public ResponseEntity<PolicyResponse> policy(@RequestParam String platform) {
        var policy = properties.policy(platform);
        if (!policy.enabled()) return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new PolicyResponse(
                policy.latestVersion(), policy.minimumSupportedVersion(), policy.storeUrl()));
    }

    public record PolicyResponse(String latestVersion, String minimumSupportedVersion, URI storeUrl) { }
}
