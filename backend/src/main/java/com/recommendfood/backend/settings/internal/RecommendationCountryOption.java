package com.recommendfood.backend.settings.internal;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "recommendation_country_options")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecommendationCountryOption extends RecommendationOption {
}
