package com.recommendfood.backend.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import com.fasterxml.jackson.databind.ObjectMapper;

class JwtTokenServiceSpringTest {

    @Test
    void springSelectsDependencyInjectionConstructor() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean("objectMapper", ObjectMapper.class, () -> new ObjectMapper());
            context.registerBean(Clock.class, Clock::systemUTC);
            context.registerBean(
                    AuthProperties.class,
                    () -> new AuthProperties("test-secret", Duration.ofMinutes(30), Duration.ofDays(30))
            );
            context.register(JwtTokenService.class);
            context.refresh();

            assertThat(context.getBean(JwtTokenService.class)).isNotNull();
        }
    }
}
