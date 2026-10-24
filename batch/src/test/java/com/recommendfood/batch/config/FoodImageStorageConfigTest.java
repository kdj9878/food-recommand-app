package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetSocketAddress;
import java.net.URI;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import com.sun.net.httpserver.HttpServer;
import com.recommendfood.batch.service.FoodImageAvailability;
import com.recommendfood.batch.service.LocalFoodImageAvailability;
import com.recommendfood.batch.service.S3FoodImageAvailability;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.services.s3.S3Client;

class FoodImageStorageConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(FoodImageStorageConfig.class);

    @Test
    void defaultLocalModeNeedsNoAwsSettingsOrClient() {
        runner.withPropertyValues("mukbang.collection.food-image-directory=images").run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(FoodImageAvailability.class)
                    .doesNotHaveBean(S3Client.class);
            assertThat(context.getBean(FoodImageAvailability.class)).isInstanceOf(LocalFoodImageAvailability.class);
        });
    }

    @Test
    void localModeRequiresDirectoryAtStartup() {
        runner.run(context -> assertThat(context).hasFailed()
                .getFailure().hasRootCauseMessage("Food image directory is required for local storage."));
    }

    @Test
    void s3ModeNeedsNoLocalDirectoryAndBuildsClientWithoutNetworkCalls() {
        runner.withPropertyValues("food.images.type=s3", "food.images.bucket=test-food-images",
                "food.images.region=ap-northeast-2").run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(S3Client.class)
                            .hasSingleBean(FoodImageAvailability.class);
                    assertThat(context.getBean(FoodImageAvailability.class)).isInstanceOf(S3FoodImageAvailability.class);
                });
    }

    @ParameterizedTest
    @MethodSource("invalidSettings")
    void rejectsInvalidStorageSettingsAtStartup(String[] settings, String message) {
        runner.withPropertyValues(settings).run(context -> assertThat(context).hasFailed()
                .getFailure().hasRootCauseMessage(message));
    }

    static Stream<Arguments> invalidSettings() {
        return Stream.of(
                Arguments.of(new String[] {"food.images.type=other"}, "FOOD_IMAGE_STORAGE_TYPE must be local or s3."),
                Arguments.of(new String[] {"food.images.type="}, "FOOD_IMAGE_STORAGE_TYPE must be local or s3."),
                Arguments.of(new String[] {"food.images.type=s3"}, "FOOD_IMAGES_S3_BUCKET is required for s3 storage."),
                Arguments.of(new String[] {"food.images.type=s3", "food.images.bucket= "}, "FOOD_IMAGES_S3_BUCKET is required for s3 storage."),
                Arguments.of(new String[] {"food.images.type=s3", "food.images.bucket=test-food-images"}, "AWS_REGION is required for s3 storage."),
                Arguments.of(new String[] {"food.images.type=s3", "food.images.bucket=test-food-images", "food.images.region= "}, "AWS_REGION is required for s3 storage.")
        );
    }

    @ParameterizedTest
    @MethodSource("httpScenarios")
    void sdkUsesBoundedRetriesAndHeadRequests(int initialStatus, int failures, int attempts, boolean aborts) throws Exception {
        AtomicInteger calls = new AtomicInteger();
        AtomicReference<String> request = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            request.set(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath());
            int status = calls.incrementAndGet() <= failures ? initialStatus : 200;
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
        try (S3Client client = FoodImageStorageConfig.clientBuilder(
                new FoodImageStorageProperties("s3", "test-food-images", "ap-northeast-2"))
                .endpointOverride(URI.create("http://127.0.0.1:" + server.getAddress().getPort()))
                .forcePathStyle(true)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
                .build()) {
            FoodImageAvailability storage = new S3FoodImageAvailability(client, "test-food-images");
            if (aborts) {
                assertThatThrownBy(() -> storage.exists("Kimchi Jeon")).isInstanceOf(IllegalStateException.class);
            } else {
                assertThat(storage.exists("Kimchi Jeon")).isEqualTo(initialStatus != 404);
            }
            assertThat(calls.get()).isEqualTo(attempts);
            assertThat(request.get()).isEqualTo("HEAD /test-food-images/assets/images/foods/webp-v1/kimchi-jeon.webp");
        } finally {
            server.stop(0);
        }
    }

    static Stream<Arguments> httpScenarios() {
        return Stream.of(Arguments.of(500, 1, 2, false), Arguments.of(503, 10, 3, true),
                Arguments.of(403, 10, 1, true), Arguments.of(404, 10, 1, false));
    }
}
