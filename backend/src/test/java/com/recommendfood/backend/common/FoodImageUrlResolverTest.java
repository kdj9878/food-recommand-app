package com.recommendfood.backend.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class FoodImageUrlResolverTest {

    private static final String PATH = "/assets/images/foods/kimchi-jeon.png";

    @Test
    void webpModeRewritesOnlyCanonicalRelativeFoodPngPaths() {
        var resolver = new FoodImageUrlResolver("https://cdn.example.test");
        assertThat(resolver.resolve(PATH)).isEqualTo("https://cdn.example.test/assets/images/foods/webp-v1/kimchi-jeon.webp");
        assertThat(resolver.resolve(PATH.substring(1))).isEqualTo(resolver.resolve(PATH));
        assertThat(resolver.resolve("images/other.png")).isEqualTo("https://cdn.example.test/images/other.png");
        assertThat(resolver.resolve(PATH + "?v=1#image"))
                .isEqualTo("https://cdn.example.test/assets/images/foods/webp-v1/kimchi-jeon.webp?v=1#image");
        for (String path : new String[] {"/images/other.png",
                "/assets/images/foods/webp-v1/kimchi-jeon.webp"}) {
            assertThat(resolver.resolve(path)).isEqualTo("https://cdn.example.test" + path);
        }
        assertThat(resolver.resolve("https://images.example.test" + PATH))
                .isEqualTo("https://images.example.test" + PATH);
    }

    @Test
    void contextAlwaysUsesWebpWithoutFormatSetting() {
        new ApplicationContextRunner().withUserConfiguration(FoodImageUrlResolver.class)
                .withPropertyValues("app.assets.food-images-base-url=https://cdn.example.test")
                .run(context -> assertThat(context.getBean(FoodImageUrlResolver.class).resolve(PATH))
                        .endsWith("/webp-v1/kimchi-jeon.webp"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void absentOriginIsRejected(String origin) {
        assertThatIllegalArgumentException().isThrownBy(() -> new FoodImageUrlResolver(origin))
                .withMessage("FOOD_IMAGES_BASE_URL은 필수 설정입니다.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://cdn.example.test", "https://cdn.example.test/", " https://cdn.example.test/// "})
    void configuredOriginNormalizesSlashes(String origin) {
        FoodImageUrlResolver resolver = new FoodImageUrlResolver(origin);
        assertThat(resolver.resolve(PATH)).isEqualTo("https://cdn.example.test/assets/images/foods/webp-v1/kimchi-jeon.webp");
        assertThat(resolver.resolve(PATH.substring(1))).isEqualTo(resolver.resolve(PATH));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://images.example.test/a.jpg", "https://images.example.test/a.jpg?v=1", "HTTPS://images.example.test/a.png"})
    void existingAbsoluteUrlsArePreserved(String imageUrl) {
        assertThat(new FoodImageUrlResolver("https://cdn.example.test").resolve(imageUrl)).isEqualTo(imageUrl);
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://cdn.example.test", "cdn.example.test", "https:///missing-host",
            "https://user:password@cdn.example.test", "https://cdn.example.test/images/",
            "https://cdn.example.test?version=1", "https://cdn.example.test#section", "https://bad host",
            "https://cdn.example.test:0", "https://cdn.example.test:65536"})
    void rejectsInvalidOrigins(String origin) {
        assertThatIllegalArgumentException().isThrownBy(() -> new FoodImageUrlResolver(origin));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "file:///tmp/food.png", "mailto:food@example.test", "http:/missing-host.png",
            "//other.example.test/food.png", "invalid path"})
    void rejectsInvalidImages(String imageUrl) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new FoodImageUrlResolver("https://cdn.example.test").resolve(imageUrl));
    }

    @Test
    void propertyBindsAndInvalidConfigurationFailsAtStartup() {
        new ApplicationContextRunner().withUserConfiguration(FoodImageUrlResolver.class)
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().hasRootCauseMessage("FOOD_IMAGES_BASE_URL은 필수 설정입니다."));
        new ApplicationContextRunner().withUserConfiguration(FoodImageUrlResolver.class)
                .withPropertyValues("app.assets.food-images-base-url=https://cdn.example.test/")
                .run(context -> assertThat(context.getBean(FoodImageUrlResolver.class).resolve(PATH))
                        .isEqualTo("https://cdn.example.test/assets/images/foods/webp-v1/kimchi-jeon.webp"));
        new ApplicationContextRunner().withUserConfiguration(FoodImageUrlResolver.class)
                .withPropertyValues("app.assets.food-images-base-url=http://cdn.example.test")
                .run(context -> assertThat(context).hasFailed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void emptyPropertyFailsAtStartup(String origin) {
        new ApplicationContextRunner().withUserConfiguration(FoodImageUrlResolver.class)
                .withPropertyValues("app.assets.food-images-base-url=" + origin)
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().hasRootCauseMessage("FOOD_IMAGES_BASE_URL은 필수 설정입니다."));
    }
}
