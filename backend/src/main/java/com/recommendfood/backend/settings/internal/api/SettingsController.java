package com.recommendfood.backend.settings.internal.api;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings")
class SettingsController {

    @GetMapping("/recommendation-options")
    RecommendationOptions recommendationOptions() {
        return new RecommendationOptions(
                List.of("한식", "일식", "중식", "양식", "동남아식", "멕시칸"),
                List.of("국물", "면/전골", "패스트푸드", "밥/덮밥", "분식", "가벼운 식사")
        );
    }

    record RecommendationOptions(List<String> countries, List<String> categories) {
    }
}
