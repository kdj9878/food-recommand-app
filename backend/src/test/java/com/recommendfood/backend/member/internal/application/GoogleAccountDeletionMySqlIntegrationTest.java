package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.domain.MemberStatus;
import com.recommendfood.backend.member.internal.domain.RefreshTokenRevocationReason;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class GoogleAccountDeletionMySqlIntegrationTest extends MemberAccountDeletionIntegrationTest {
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
    }

    @Autowired MemberService service;
    @Autowired MemberProfileRepository members;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoSpyBean RefreshTokenService tokens;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentRequestsWithdrawOnceWithoutCreatingAnotherAccount() throws Exception {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        UUID id = transaction.execute(status -> members.saveAndFlush(
                MemberProfile.create("google", "concurrent-deletion", null, null)).getId());
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var requests = java.util.stream.IntStream.range(0, 2).mapToObj(index -> executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Test start timeout");
                service.deleteGoogleAccount("concurrent-deletion");
                return true;
            })).toList();
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            for (var request : requests) assertThat(request.get(15, TimeUnit.SECONDS)).isTrue();
        }
        assertThat(members.findById(id).orElseThrow().getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        verify(tokens, times(1)).revokeAllForMember(eq(id), eq(RefreshTokenRevocationReason.ACCOUNT_DELETED));
        assertThat(members.findBySsoProviderAndSsoExternalId("google", "concurrent-deletion")).isEmpty();
    }
}
