package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.recommendfood.backend.member.HistoryUsageConsentReader;
import com.recommendfood.backend.member.HistoryUsageConsentStatus;
import com.recommendfood.backend.member.internal.application.HistoryUsageConsentCommandService;
import com.recommendfood.backend.member.internal.application.HistoryUsageConsentProperties;
import com.recommendfood.backend.member.internal.application.HistoryUsageConsentQueryService;
import com.recommendfood.backend.member.internal.domain.MemberHistoryUsageConsent;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.HistoryUsageConsentCommand;
import com.recommendfood.backend.member.internal.repository.MemberHistoryUsageConsentRepository;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;
import com.recommendfood.backend.searchhistory.internal.repository.FoodRecommendationExposureEventRepository;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchHistoryDeletionRepository;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchSessionRepository;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationExposureEvent;
import com.recommendfood.common.domain.searchhistory.FoodSearchSession;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.persistence.EntityManager;

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({HistoryUsageConsentQueryService.class, HistoryUsageConsentCommandService.class,
        FoodSearchHistoryDeletionRepository.class, FoodSearchHistoryConsentWithdrawalService.class,
        FoodSearchHistoryService.class, FoodRecommendationEventService.class,
        FoodSelectionEventService.class, FoodSelectionEventPersistence.class,
        HistoryUsageConsentWriteConcurrencyMySqlIntegrationTest.Config.class})
class HistoryUsageConsentWriteConcurrencyMySqlIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-11-24T12:00:00Z");
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
    }

    @Autowired PlatformTransactionManager transactionManager;
    @Autowired MemberProfileRepository members;
    @Autowired MemberHistoryUsageConsentRepository consents;
    @Autowired FoodSearchSessionRepository sessions;
    @Autowired FoodRecommendationExposureEventRepository exposures;
    @Autowired HistoryUsageConsentCommandService commandService;
    @Autowired HistoryUsageConsentQueryService queryService;
    @Autowired FoodSearchHistoryService searchService;
    @Autowired FoodSelectionEventService selectionService;
    @Autowired FoodRecommendationEventService recommendationService;
    @Autowired EntityManager entityManager;
    @Autowired Gate gate;
    @MockitoBean FoodSearchDuplicateCache duplicateCache;
    @MockitoBean FoodSearchPreferenceCache preferenceCache;

    @BeforeEach void configureReservation() {
        gate.memberId = null;
        gate.before = () -> {};
        gate.after = () -> {};
        when(duplicateCache.reserve(any(), any(), any(), any(), any())).thenAnswer(invocation ->
                new FoodSearchDuplicateReservation(invocation.getArgument(2), invocation.getArgument(3), "pending", true));
    }

    enum WriteKind { SEARCH, SEARCH_SELECTION, EXPOSURE, RECOMMENDATION_SELECTION }
    record Fixture(UUID memberId, UUID sessionId, UUID exposureId, UUID eventId) {}

    @ParameterizedTest
    @EnumSource(WriteKind.class)
    void writerFirstMakesWithdrawalWaitThenDeletesAllHistory(WriteKind kind) throws Exception {
        var fixture = fixture();
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        gate.memberId = fixture.memberId();
        gate.after = () -> { locked.countDown(); await(release); };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var writer = executor.submit(() -> write(kind, fixture));
            Future<?> withdrawal;
            try {
                await(locked);
                var started = new CountDownLatch(1);
                withdrawal = executor.submit(() -> {
                    started.countDown();
                    return commandService.updateConsent(fixture.memberId(), new HistoryUsageConsentCommand(false, null));
                });
                await(started);
                assertBlocked(withdrawal);
            } finally { release.countDown(); }
            assertThat(writer.get(15, TimeUnit.SECONDS)).isTrue();
            withdrawal.get(15, TimeUnit.SECONDS);
        }
        assertHistoryDeleted(fixture.memberId());
    }

    @ParameterizedTest
    @EnumSource(WriteKind.class)
    void withdrawalFirstBlocksWriterThenReturnsNotRecorded(WriteKind kind) throws Exception {
        var fixture = fixture();
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var withdrawal = executor.submit(() -> tx().execute(status -> {
                commandService.updateConsent(fixture.memberId(), new HistoryUsageConsentCommand(false, null));
                locked.countDown();
                await(release);
                return null;
            }));
            Future<Boolean> writer;
            try {
                await(locked);
                var started = new CountDownLatch(1);
                writer = executor.submit(() -> { started.countDown(); return write(kind, fixture); });
                await(started);
                assertBlocked(writer);
            } finally { release.countDown(); }
            withdrawal.get(15, TimeUnit.SECONDS);
            assertThat(writer.get(15, TimeUnit.SECONDS)).isFalse();
        }
        assertHistoryDeleted(fixture.memberId());
    }

    @ParameterizedTest
    @EnumSource(WriteKind.class)
    void ignoresConsentCachedBeforeWithdrawalInRepeatableReadTransaction(WriteKind kind) throws Exception {
        var fixture = fixture();
        var snapshotRead = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var writer = executor.submit(() -> tx().execute(status -> {
                assertThat(queryService.hasConsent(fixture.memberId())).isTrue();
                snapshotRead.countDown();
                await(resume);
                return write(kind, fixture);
            }));
            try {
                await(snapshotRead);
                commandService.updateConsent(fixture.memberId(), new HistoryUsageConsentCommand(false, null));
            } finally { resume.countDown(); }
            assertThat(writer.get(15, TimeUnit.SECONDS)).isFalse();
        }
        assertHistoryDeleted(fixture.memberId());
    }

    @Test void memberLockDoesNotBlockOtherMembers() throws Exception {
        var first = fixture();
        var second = fixture();
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        gate.memberId = first.memberId();
        gate.after = () -> { locked.countDown(); await(release); };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var writer = executor.submit(() -> write(WriteKind.EXPOSURE, first));
            try {
                await(locked);
                assertThat(executor.submit(() -> write(WriteKind.EXPOSURE, second)).get(5, TimeUnit.SECONDS)).isTrue();
            } finally { release.countDown(); }
            assertThat(writer.get(15, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test void guardRequiresTransactionAndMemberId() {
        assertThatThrownBy(() -> queryService.hasConsentForUpdate(UUID.randomUUID()))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThatThrownBy(() -> tx().execute(status -> queryService.hasConsentForUpdate(null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("회원 ID는 필수입니다.");
    }

    @Test void guardRejectsMissingMemberMissingConsentOldPolicyAndInactiveMember() {
        assertThat(tx().<Boolean>execute(status -> queryService.hasConsentForUpdate(UUID.randomUUID()))).isFalse();
        var member = members.saveAndFlush(MemberProfile.create("google", UUID.randomUUID().toString(), null, null));
        assertThat(tx().<Boolean>execute(status -> queryService.hasConsentForUpdate(member.getId()))).isFalse();
        consents.saveAndFlush(MemberHistoryUsageConsent.consented(member.getId(), "old-policy", NOW));
        assertThat(tx().<Boolean>execute(status -> queryService.hasConsentForUpdate(member.getId()))).isFalse();
        tx().executeWithoutResult(status -> {
            consents.findById(member.getId()).orElseThrow().consent("v1", NOW);
            members.findById(member.getId()).orElseThrow().withdraw(NOW);
        });
        assertThat(tx().<Boolean>execute(status -> queryService.hasConsentForUpdate(member.getId()))).isFalse();
    }

    private boolean write(WriteKind kind, Fixture fixture) {
        return switch (kind) {
            case SEARCH -> searchService.record(fixture.memberId(),
                    new FoodSearchRecordCommand("라멘", Set.of(), Set.of(), Set.of(), 1)).recorded();
            case SEARCH_SELECTION -> selectionService.record(fixture.memberId(), fixture.sessionId(),
                    new FoodSelectionRecordCommand(fixture.eventId(), 1L, 0)).recorded();
            case EXPOSURE -> recommendationService.recordExposure(fixture.memberId(), List.of(1L)).isPresent();
            case RECOMMENDATION_SELECTION -> recommendationService.recordSelection(fixture.memberId(),
                    fixture.exposureId(), fixture.eventId(), 1L, 0).recorded();
        };
    }

    private Fixture fixture() {
        return tx().execute(status -> {
            var member = members.saveAndFlush(MemberProfile.create("google", UUID.randomUUID().toString(), null, null));
            consents.saveAndFlush(MemberHistoryUsageConsent.consented(member.getId(), "v1", NOW));
            var session = UUID.randomUUID();
            sessions.saveAndFlush(FoodSearchSession.create(session, member.getId(), "라멘", Set.of(), Set.of(), Set.of(), 1, NOW));
            var exposure = UUID.randomUUID();
            exposures.saveAndFlush(FoodRecommendationExposureEvent.create(exposure, member.getId(), 1L, 0, "v1", NOW));
            return new Fixture(member.getId(), session, exposure, UUID.randomUUID());
        });
    }

    private void assertHistoryDeleted(UUID memberId) {
        assertThat(queryService.hasConsent(memberId)).isFalse();
        tx().executeWithoutResult(status -> {
            for (String entity : List.of("FoodSearchSession", "FoodSelectionEvent", "FoodRecommendationExposureEvent")) {
                assertThat(entityManager.createQuery("select count(e) from " + entity + " e where e.memberId = :id", Long.class)
                        .setParameter("id", memberId).getSingleResult()).isZero();
            }
        });
    }

    private TransactionTemplate tx() { return new TransactionTemplate(transactionManager); }
    private static void await(CountDownLatch latch) {
        try { assertThat(latch.await(15, TimeUnit.SECONDS)).isTrue(); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new AssertionError(e); }
    }
    private static void assertBlocked(Future<?> future) {
        assertThatThrownBy(() -> future.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
    }

    static class Gate {
        volatile UUID memberId;
        volatile Runnable before = () -> {};
        volatile Runnable after = () -> {};
    }

    @TestConfiguration
    static class Config {
        @Bean Clock clock() { return Clock.fixed(NOW, ZoneOffset.UTC); }
        @Bean HistoryUsageConsentProperties consentProperties() { return new HistoryUsageConsentProperties("v1"); }
        @Bean FoodSearchPreferencePolicyProperties preferenceProperties() { return new FoodSearchPreferencePolicyProperties("v1"); }
        @Bean FoodSearchHistoryProperties historyProperties() { return new FoodSearchHistoryProperties(Duration.ofMinutes(5)); }
        @Bean HistoryUsageConsentMetrics metrics() { return new HistoryUsageConsentMetrics(new SimpleMeterRegistry()); }
        @Bean Gate gate() { return new Gate(); }
        @Bean @Primary
        HistoryUsageConsentReader guardedReader(HistoryUsageConsentQueryService delegate, Gate gate) {
            return new HistoryUsageConsentReader() {
                @Override public HistoryUsageConsentStatus getConsentStatus(UUID memberId) {
                    return delegate.getConsentStatus(memberId);
                }
                @Override public boolean hasConsentForUpdate(UUID memberId) {
                    if (memberId.equals(gate.memberId)) gate.before.run();
                    boolean allowed = delegate.hasConsentForUpdate(memberId);
                    if (memberId.equals(gate.memberId)) gate.after.run();
                    return allowed;
                }
            };
        }
    }
}
