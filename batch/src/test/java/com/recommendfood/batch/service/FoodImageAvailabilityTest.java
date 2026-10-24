package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

class FoodImageAvailabilityTest {

    @TempDir
    Path directory;

    @Test
    void webpModeRequiresPublishedVariantInsteadOfOriginalPng() {
        S3Client client = mock(S3Client.class);
        when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder().build());
        assertThat(new S3FoodImageAvailability(client, "test-food-images").exists("Kimchi Jeon")).isTrue();
        verify(client).headObject(HeadObjectRequest.builder().bucket("test-food-images")
                .key("assets/images/foods/webp-v1/kimchi-jeon.webp").build());
    }

    @Test
    void localStorageChecksSlugPngAndRejectsDirectories() throws Exception {
        FoodImageAvailability storage = new LocalFoodImageAvailability(directory.toString());
        assertThat(storage.exists("Kimchi Jeon")).isFalse();
        Files.createDirectory(directory.resolve("kimchi-jeon.png"));
        assertThat(storage.exists("Kimchi Jeon")).isFalse();
        Files.write(directory.resolve("kimchi-jjigae.png"), new byte[] {1});
        assertThat(storage.exists("Kimchi Jjigae")).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void localStorageRequiresDirectory(String path) {
        assertThatThrownBy(() -> new LocalFoodImageAvailability(path))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void s3UsesHeadWithSharedSlugContract() {
        S3Client client = mock(S3Client.class);
        when(client.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder().build());
        assertThat(new S3FoodImageAvailability(client, "test-food-images").exists("Kimchi Jeon")).isTrue();
        verify(client).headObject(HeadObjectRequest.builder().bucket("test-food-images")
                .key("assets/images/foods/webp-v1/kimchi-jeon.webp").build());
    }

    @Test
    void only404MeansMissingImage() {
        S3Client client = mock(S3Client.class);
        when(client.headObject(any(HeadObjectRequest.class)))
                .thenThrow(S3Exception.builder().statusCode(404).build());
        assertThat(new S3FoodImageAvailability(client, "test-food-images").exists("Kimchi Jeon")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 403, 429, 500, 503})
    void serviceErrorsAbortInsteadOfSkippingFood(int status) {
        S3Client client = mock(S3Client.class);
        var failure = S3Exception.builder().statusCode(status).build();
        when(client.headObject(any(HeadObjectRequest.class))).thenThrow(failure);
        assertThatThrownBy(() -> new S3FoodImageAvailability(client, "test-food-images").exists("Kimchi Jeon"))
                .isInstanceOf(IllegalStateException.class).hasCause(failure);
    }

    @Test
    void transportOrCredentialErrorsAbortInsteadOfSkippingFood() {
        S3Client client = mock(S3Client.class);
        SdkClientException failure = SdkClientException.create("timeout or missing credentials");
        when(client.headObject(any(HeadObjectRequest.class))).thenThrow(failure);
        assertThatThrownBy(() -> new S3FoodImageAvailability(client, "test-food-images").exists("Kimchi Jeon"))
                .isInstanceOf(IllegalStateException.class).hasCause(failure);
    }
}
