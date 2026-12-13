package com.recommendfood.common.localization;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

import com.recommendfood.common.domain.FoodAiRecipe;

/**
 * 레시피 ID 재생성과 무관하게 검수한 조리 원문을 식별하는 공유 해시를 계산한다.
 */
public final class RecipeSourceFingerprint {
    private RecipeSourceFingerprint() {}

    /**
     * 원문 필드를 고정 순서·UTF-8 바이트 길이(U32 big-endian) 접두사로 직렬화해 SHA-256을 계산한다.
     * 버전·요약·분량·시간·난이도·출처·재료 개수/이름/양·단계 개수/내용 순서이며 숫자는 십진 문자열이다.
     * ID·번역문은 제외하고 원문 문자열은 정규화하지 않는다.
     *
     * @param recipe 검수 기준 레시피. null 불가
     * @return 소문자 64자리 해시
     * @throws NullPointerException 원문 레시피가 없는 경우
     * @throws IllegalStateException 실행 환경에서 SHA-256을 제공하지 않는 경우
     */
    public static String of(FoodAiRecipe recipe) {
        Objects.requireNonNull(recipe, "원문 레시피가 필요합니다.");
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            add(digest, "recipe-source:v1");
            add(digest, recipe.getSummary());
            add(digest, recipe.getServing());
            add(digest, Integer.toString(recipe.getCookingTimeMinutes()));
            add(digest, recipe.getDifficulty());
            add(digest, recipe.getSourceType());
            add(digest, Integer.toString(recipe.getIngredients().size()));
            recipe.getIngredients().forEach(item -> { add(digest, item.getName()); add(digest, item.getAmount()); });
            add(digest, Integer.toString(recipe.getSteps().size()));
            recipe.getSteps().forEach(step -> add(digest, step));
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 해시 알고리즘을 사용할 수 없습니다.", exception);
        }
    }

    private static void add(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
        digest.update(bytes);
    }
}
