package com.recommendfood.backend.member.internal.records;

import java.util.Set;

public record MemberRecommendationPreferencesCommand(
        Set<String> cuisineTypeCodes,
        Set<String> categoryCodes
) {
}
