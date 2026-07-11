package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import com.recommendfood.backend.common.AuthProperties;
import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.domain.MemberRefreshToken;
import com.recommendfood.backend.member.internal.domain.RefreshTokenRevocationReason;
import com.recommendfood.backend.member.internal.records.DeviceSessionInfo;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;
import com.recommendfood.backend.member.internal.repository.MemberRefreshTokenRepository;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({RefreshTokenService.class, RefreshTokenReuseMySqlIntegrationTest.Config.class})
@Testcontainers(disabledWithoutDocker = true)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class RefreshTokenReuseMySqlIntegrationTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("recommend_food_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
    }

    @Autowired RefreshTokenService refreshTokenService;
    @Autowired MemberProfileRepository memberProfileRepository;
    @Autowired MemberRefreshTokenRepository refreshTokenRepository;

    @DisplayName("토큰 재사용 예외 후에도 패밀리 폐기 상태를 MySQL에 커밋한다")
    @Test
    void reuseDetectionCommitsWholeFamilyRevocationDespiteThrownException() {
        MemberProfile member = memberProfileRepository.saveAndFlush(MemberProfile.create(
                "google", "external", "user@example.com", null, "회원", null, null
        ));
        DeviceSessionInfo device = new DeviceSessionInfo("device-1", "android");
        String firstToken = refreshTokenService.issue(member, device).refreshToken();
        refreshTokenService.rotate(firstToken);

        assertThatThrownBy(() -> refreshTokenService.rotate(firstToken))
                .isInstanceOf(RefreshTokenReuseException.class);

        List<MemberRefreshToken> family = refreshTokenRepository.findAllByMemberId(member.getId());
        assertThat(family).hasSize(2);
        assertThat(family).anySatisfy(token ->
                assertThat(token.getRevocationReason()).isEqualTo(RefreshTokenRevocationReason.ROTATED)
        );
        assertThat(family).anySatisfy(token -> {
            assertThat(token.getRevocationReason()).isEqualTo(RefreshTokenRevocationReason.REUSE_DETECTED);
            assertThat(token.getRevokedAt()).isNotNull();
        });
    }

    @TestConfiguration
    static class Config {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-07-11T00:00:00Z"), ZoneOffset.UTC);
        }

        @Bean
        AuthProperties authProperties() {
            return new AuthProperties("test-secret", Duration.ofMinutes(30), Duration.ofDays(30));
        }

        @Bean
        JwtTokenService jwtTokenService() {
            JwtTokenService service = org.mockito.Mockito.mock(JwtTokenService.class);
            given(service.issueAccessToken(any())).willReturn("access-token");
            return service;
        }
    }
}
