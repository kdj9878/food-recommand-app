package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.repository.AppleTokenRevocationJobRepository;
import com.recommendfood.backend.member.internal.repository.MemberAppleCredentialRepository;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

import jakarta.persistence.EntityManager;

@DataJpaTest
@Import({
        AppleCredentialService.class,
        AppleTokenRevocationService.class,
        AppleRefreshTokenCipher.class,
        AppleCredentialServiceIntegrationTest.Config.class
})
class AppleCredentialServiceIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-10-20T00:00:00Z");

    @Autowired
    private AppleCredentialService credentialService;

    @Autowired
    private MemberAppleCredentialRepository credentialRepository;

    @Autowired
    private MemberProfileRepository memberRepository;

    @Autowired
    private AppleTokenRevocationJobRepository revocationJobRepository;

    @Autowired
    private AppleTokenRevocationService revocationService;

    @Autowired
    private EntityManager entityManager;

    @DisplayName("Apple refresh token을 암호문과 nonce로 저장하고 다시 복호화한다")
    @Test
    void storesAndDecryptsRefreshToken() {
        MemberProfile member = memberRepository.saveAndFlush(
                MemberProfile.create("apple", "apple-subject", null, null)
        );

        credentialService.store(member, "apple-refresh-token");
        credentialRepository.flush();
        entityManager.clear();

        var stored = credentialRepository.findById(member.getId()).orElseThrow();
        assertThat(stored.getEncryptedRefreshToken())
                .isNotEqualTo("apple-refresh-token".getBytes(StandardCharsets.UTF_8))
                .hasSize("apple-refresh-token".getBytes(StandardCharsets.UTF_8).length + 16);
        assertThat(stored.getEncryptionIv()).hasSize(12);
        assertThat(stored.getKeyVersion()).isEqualTo("v1");
        assertThat(stored.getCreatedAt()).isEqualTo(NOW);
        assertThat(stored.getUpdatedAt()).isEqualTo(NOW);
        assertThat(credentialService.findRefreshToken(member.getId()))
                .contains("apple-refresh-token");
    }

    @DisplayName("같은 Apple 회원이 재로그인하면 credential 한 건을 최신 token으로 갱신한다")
    @Test
    void replacesCredentialOnLogin() {
        MemberProfile member = memberRepository.saveAndFlush(
                MemberProfile.create("apple", "returning-subject", null, null)
        );
        credentialService.store(member, "first-refresh-token");
        credentialService.store(member, "second-refresh-token");
        credentialRepository.flush();
        entityManager.clear();

        assertThat(credentialRepository.count()).isOne();
        assertThat(credentialService.findRefreshToken(member.getId()))
                .contains("second-refresh-token");
    }

    @DisplayName("회원 탈퇴 준비는 credential을 제거하고 동일 암호문을 철회 outbox로 이동한다")
    @Test
    void movesCredentialToRevocationOutbox() {
        MemberProfile member = memberRepository.saveAndFlush(
                MemberProfile.create("apple", "withdrawn-subject", null, null)
        );
        credentialService.store(member, "apple-refresh-token");

        revocationService.scheduleForMember(member.getId());
        credentialRepository.flush();
        revocationJobRepository.flush();
        entityManager.clear();

        assertThat(credentialRepository.findById(member.getId())).isEmpty();
        var job = revocationJobRepository.findAll().getFirst();
        assertThat(job.getMemberId()).isEqualTo(member.getId());
        assertThat(job.getAttemptCount()).isZero();
        assertThat(job.getNextAttemptAt()).isEqualTo(NOW);
    }

    @TestConfiguration
    static class Config {
        @Bean
        AppleCredentialEncryptionProperties appleCredentialEncryptionProperties() {
            byte[] key = new byte[32];
            for (int index = 0; index < key.length; index++) {
                key[index] = (byte) (index + 1);
            }
            return new AppleCredentialEncryptionProperties(
                    "v1",
                    "v1=" + Base64.getEncoder().encodeToString(key)
            );
        }

        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
