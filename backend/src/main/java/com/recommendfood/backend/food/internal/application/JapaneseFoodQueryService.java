package com.recommendfood.backend.food.internal.application;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.common.localization.ContentLanguageUnavailableException;
import com.recommendfood.backend.food.AiRecipeSummary;
import com.recommendfood.backend.food.FoodSummary;
import com.recommendfood.backend.food.internal.records.FoodRecommendationSummary;
import com.recommendfood.backend.food.internal.repository.FoodTranslationRepository;
import com.recommendfood.backend.food.internal.repository.FoodTranslationRepository.OptionNames;
import com.recommendfood.backend.food.internal.repository.FoodTranslationRepository.RecipeText;
import com.recommendfood.common.domain.Food;
import com.recommendfood.common.domain.FoodAiRecipe;
import com.recommendfood.common.localization.RecipeSourceFingerprint;
import com.recommendfood.common.localization.ContentLanguage;

import lombok.RequiredArgsConstructor;

/**
 * 음식 ID와 추천 순서를 유지하며 마지막 일본어 검수본을 조립한다.
 *
 * <p>핵심 원문의 변경만으로 기존 검수본을 제외하지 않으며 음식 표시값·레시피를 한국어로 대체하지 않는다.
 * 영상은 한국 서비스의 공개 가능한 원본을 공유하고 경과 시간·횟수만 일본어로 변환한다.</p>
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JapaneseFoodQueryService {
    private final FoodTranslationRepository translations;
    private final FoodSummaryMapper foodSummaryMapper;

    /**
     * 전체 카탈로그에 일본어 음식 검수본이 존재하는지 검사한다.
     *
     * @throws ContentLanguageUnavailableException 검수본이 없는 음식이 존재하는 경우
     */
    public void requireReadyCatalog() {
        if (!translations.catalogReady()) throw new ContentLanguageUnavailableException();
    }

    /**
     * 추천·검색에서 선택한 음식의 표시값을 일본어 검수본으로 변환한다.
     *
     * @param foods 선택된 순서의 음식 목록
     * @return 입력의 ID와 순서를 유지한 일본어 요약. 입력이 비어 있으면 빈 목록
     * @throws ContentLanguageUnavailableException 카탈로그의 음식 검수본 또는 필요한 옵션 표시명이 없는 경우
     */
    public List<FoodRecommendationSummary> recommendations(List<Food> foods) {
        if (foods.isEmpty()) return List.of();
        requireReadyCatalog();
        var texts = translations.foods(ids(foods));
        var options = translations.options();
        return foods.stream().map(food -> {
            var text = require(texts, food.getId());
            return new FoodRecommendationSummary(food.getId(), require(options.cuisines(), food.getCuisineType()),
                    require(options.categories(), food.getCategory()), text.name(), text.shortDescription(), food.getImageUrl());
        }).toList();
    }

    /**
     * 상세·좋아요에 사용할 일본어 음식 정보를 조립한다.
     *
     * <p>레시피 검수본이 없거나 원문 해시·재료/단계 개수가 다르면 레시피는 null이다.
     * 영상은 기존 공개 조건을 통과한 한국 서비스의 원본을 제공하고 표시 메타데이터만 일본어로 변환한다.</p>
     *
     * @param foods 조회할 음식 목록
     * @return 입력의 ID와 순서를 유지한 상세 정보. 입력이 비어 있으면 빈 목록
     * @throws ContentLanguageUnavailableException 카탈로그의 음식 검수본 또는 필요한 옵션 표시명이 없는 경우
     */
    public List<FoodSummary> details(List<Food> foods) {
        if (foods.isEmpty()) return List.of();
        requireReadyCatalog();
        var texts = translations.foods(ids(foods));
        var options = translations.options();
        var recipes = translations.recipes(ids(foods));
        return foods.stream().map(food -> {
            var text = require(texts, food.getId());
            return new FoodSummary(food.getId(), text.name(), require(options.cuisines(), food.getCuisineType()),
                    require(options.categories(), food.getCategory()), text.shortDescription(), text.description(), food.getImageUrl(),
                    food.getTags().stream().map(tag -> displayTag(options, tag)).toList(),
                    foodSummaryMapper.toMukbangVideoSummaries(food, ContentLanguage.JAPANESE),
                    recipe(food.getAiRecipe(), recipes.get(food.getId())));
        }).toList();
    }

    private List<Long> ids(Collection<Food> foods) {
        return foods.stream().map(Food::getId).toList();
    }

    private String displayTag(OptionNames names, String tag) {
        String value = names.tags().get(tag);
        if (value == null) value = names.cuisines().get(tag);
        if (value == null) value = names.categories().get(tag);
        if (value == null) throw new ContentLanguageUnavailableException();
        return value;
    }

    private <K, V> V require(Map<K, V> values, K key) {
        V value = values.get(key);
        if (value == null) throw new ContentLanguageUnavailableException();
        return value;
    }

    private AiRecipeSummary recipe(FoodAiRecipe source, RecipeText text) {
        if (source == null || text == null || !RecipeSourceFingerprint.of(source).equals(text.sourceHash())
                || source.getIngredients().size() != text.ingredients().size() || source.getSteps().size() != text.steps().size()) {
            return null;
        }
        return new AiRecipeSummary(text.summary(), text.serving(), source.getCookingTimeMinutes(), source.getDifficulty(),
                source.getSourceType(), text.ingredients(), text.steps());
    }
}
