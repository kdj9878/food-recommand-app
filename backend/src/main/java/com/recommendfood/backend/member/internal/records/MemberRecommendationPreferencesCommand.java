package com.recommendfood.backend.member.internal.records;

import java.util.Set;

public record MemberRecommendationPreferencesCommand(
        Set<String> countryCodes,
        Set<String> categoryCodes
) {
}
