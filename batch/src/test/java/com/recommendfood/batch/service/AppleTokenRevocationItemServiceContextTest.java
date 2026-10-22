package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import java.util.Base64;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import com.recommendfood.batch.client.AppleTokenRevocationClient;
import com.recommendfood.batch.config.AppleTokenRevocationProperties;
import com.recommendfood.batch.repository.AppleTokenRevocationRepository;

class AppleTokenRevocationItemServiceContextTest {

    @DisplayName("Spring 컨텍스트는 운영용 생성자로 Apple 철회 작업 처리기를 생성한다")
    @Test
    void createsItemServiceWithOperationalConstructor() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(
                    AppleTokenRevocationRepository.class,
                    () -> mock(AppleTokenRevocationRepository.class)
            );
            context.registerBean(
                    AppleTokenRevocationClient.class,
                    () -> mock(AppleTokenRevocationClient.class)
            );
            context.registerBean(AppleTokenRevocationProperties.class, this::properties);
            context.registerBean(
                    AppleTokenRevocationMetrics.class,
                    () -> mock(AppleTokenRevocationMetrics.class)
            );
            context.register(AppleTokenRevocationItemService.class);

            context.refresh();

            assertThat(context.getBean(AppleTokenRevocationItemService.class)).isNotNull();
        }
    }

    private AppleTokenRevocationProperties properties() {
        return new AppleTokenRevocationProperties(
                true,
                "0 * * * * *",
                20,
                10,
                Duration.ofMinutes(1),
                Duration.ofHours(6),
                "xyz.meochuri.app",
                "team",
                "key",
                "private",
                "v1=" + Base64.getEncoder().encodeToString(new byte[32])
        );
    }
}
