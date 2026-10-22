package com.recommendfood.batch.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import java.util.Base64;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import com.recommendfood.batch.config.AppleTokenRevocationProperties;
import com.recommendfood.common.security.AppleClientSecretGenerator;

class AppleTokenRevocationClientContextTest {

    @DisplayName("Spring 컨텍스트는 운영용 생성자로 Apple 철회 클라이언트를 생성한다")
    @Test
    void createsClientWithOperationalConstructor() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(AppleTokenRevocationProperties.class, this::properties);
            context.registerBean(
                    AppleClientSecretGenerator.class,
                    () -> mock(AppleClientSecretGenerator.class)
            );
            context.register(AppleTokenRevocationClient.class);

            context.refresh();

            assertThat(context.getBean(AppleTokenRevocationClient.class)).isNotNull();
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
