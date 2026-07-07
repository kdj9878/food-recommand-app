package com.recommendfood.backend.member.internal.records;

import java.util.Set;

public record MemberRecommendationPreferencesResponse(
        Set<String> cuisineTypeCodes,
        Set<String> categoryCodes
) {
}
