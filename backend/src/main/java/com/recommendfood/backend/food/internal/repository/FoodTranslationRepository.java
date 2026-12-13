package com.recommendfood.backend.food.internal.repository;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.recommendfood.backend.food.AiRecipeIngredientSummary;

/**
 * 검수된 일본어 콘텐츠를 음식 ID 집합 단위로 조회한다.
 *
 * <p>초안 저장과 원문 해시 갱신은 게시 경계에서 담당하며 한국어 대체값을 반환하지 않는다.</p>
 */
@Repository
public class FoodTranslationRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public FoodTranslationRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 전체 음식의 일본어 핵심 검수본 준비 여부를 조회한다.
     *
     * @return 검수본이 없는 음식이 없으면 true. 원문 해시 불일치는 준비 여부에 영향을 주지 않음
     */
    public boolean catalogReady() {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT NOT EXISTS (SELECT 1 FROM foods f LEFT JOIN food_translations t
                ON t.food_id=f.id AND t.locale='ja' WHERE t.food_id IS NULL)
                """, Map.of(), Boolean.class));
    }

    /**
     * 음식 이름과 설명의 마지막 일본어 검수본을 일괄 조회한다.
     *
     * @param ids 조회할 음식 ID 집합
     * @return 음식 ID별 검수본. 입력이 비어 있으면 빈 맵이며 검수본이 없는 ID는 제외
     */
    public Map<Long, FoodText> foods(Collection<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        var result = new HashMap<Long, FoodText>();
        jdbc.query("SELECT food_id,name,short_description,description FROM food_translations WHERE locale='ja' AND food_id IN (:ids)",
                Map.of("ids", ids), (org.springframework.jdbc.core.RowCallbackHandler) row -> result.put(row.getLong("food_id"),
                        new FoodText(row.getString("name"), row.getString("short_description"), row.getString("description"))));
        return Map.copyOf(result);
    }

    /**
     * 요리 유형·카테고리·태그의 일본어 옵션 표시명을 조회한다.
     *
     * @return 종류별 코드에 대응하는 마지막 검수본. 원문 이름의 변경만으로 제외하지 않음
     */
    public OptionNames options() {
        return new OptionNames(optionNames("food_cuisine_type_option_translations"),
                optionNames("food_category_option_translations"), optionNames("food_tag_option_translations"));
    }

    private Map<String, String> optionNames(String table) {
        var result = new HashMap<String, String>();
        // 테이블 이름은 위의 고정 세 호출에서만 전달되는 내부 상수
        jdbc.query("SELECT option_cd, option_name FROM " + table + " WHERE locale='ja'", Map.of(),
                (org.springframework.jdbc.core.RowCallbackHandler) row -> result.put(row.getString("option_cd"), row.getString("option_name")));
        return Map.copyOf(result);
    }

    /**
     * 일본어 레시피와 순서가 있는 재료·단계를 일괄 조회한다.
     *
     * <p>재료·단계가 없거나 순번이 0부터 연속되지 않는 번역은 제외한다.
     * 현재 원문 해시와의 일치 여부는 호출자가 검사한다.</p>
     *
     * @param ids 조회할 음식 ID 집합
     * @return 음식 ID별 레시피 검수본. 입력이 비어 있으면 빈 맵
     */
    public Map<Long, RecipeText> recipes(Collection<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        var params = Map.of("ids", ids);
        var heads = jdbc.query("SELECT id,food_id,summary,serving,source_hash FROM food_ai_recipe_translations WHERE locale='ja' AND food_id IN (:ids)",
                params, (row, index) -> new RecipeHead(row.getLong("id"), row.getLong("food_id"), row.getString("summary"),
                        row.getString("serving"), row.getString("source_hash")));
        if (heads.isEmpty()) return Map.of();
        var translationIds = Map.of("ids", heads.stream().map(RecipeHead::id).toList());
        var invalid = new HashSet<Long>();
        var ingredients = new HashMap<Long, List<AiRecipeIngredientSummary>>();
        var steps = new HashMap<Long, List<String>>();
        jdbc.query("SELECT * FROM food_ai_recipe_translation_ingredients WHERE translation_id IN (:ids) ORDER BY translation_id,ingredient_order",
                translationIds, (org.springframework.jdbc.core.RowCallbackHandler) row -> {
                    long id = row.getLong("translation_id");
                    var list = ingredients.computeIfAbsent(id, ignored -> new ArrayList<>());
                    if (row.getInt("ingredient_order") != list.size()) invalid.add(id);
                    list.add(new AiRecipeIngredientSummary(row.getString("ingredient_name"), row.getString("amount")));
                });
        jdbc.query("SELECT * FROM food_ai_recipe_translation_steps WHERE translation_id IN (:ids) ORDER BY translation_id,step_order",
                translationIds, (org.springframework.jdbc.core.RowCallbackHandler) row -> {
                    long id = row.getLong("translation_id");
                    var list = steps.computeIfAbsent(id, ignored -> new ArrayList<>());
                    if (row.getInt("step_order") != list.size()) invalid.add(id);
                    list.add(row.getString("step"));
                });
        var result = new HashMap<Long, RecipeText>();
        for (var head : heads) {
            if (!invalid.contains(head.id()) && ingredients.containsKey(head.id()) && steps.containsKey(head.id())) {
                result.put(head.foodId(), new RecipeText(head.summary(), head.serving(), head.hash(),
                        List.copyOf(ingredients.get(head.id())), List.copyOf(steps.get(head.id()))));
            }
        }
        return Map.copyOf(result);
    }

    public record FoodText(String name, String shortDescription, String description) {}
    public record OptionNames(Map<String, String> cuisines, Map<String, String> categories, Map<String, String> tags) {}
    public record RecipeText(String summary, String serving, String sourceHash,
                             List<AiRecipeIngredientSummary> ingredients, List<String> steps) {}
    private record RecipeHead(long id, long foodId, String summary, String serving, String hash) {}
}
