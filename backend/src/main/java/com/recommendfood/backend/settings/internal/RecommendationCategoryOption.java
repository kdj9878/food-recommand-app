package com.recommendfood.backend.settings.internal;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 추천 음식 카테고리 옵션
 * 
 * @author dongjun Kang
 * @since: 2026-06-26
 */
@Entity
@Table(name = "recommendation_category_options")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecommendationCategoryOption extends RecommendationOption {
}
