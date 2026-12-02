package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.nio.ByteBuffer;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.configuration.annotation.EnableBatchProcessing;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import com.recommendfood.batch.repository.FoodSearchPreferenceAggregateRepository;
import com.recommendfood.batch.repository.FoodSearchPreferenceAggregationRunRepository;
import com.recommendfood.batch.repository.FoodSearchSessionBatchRepository;
import com.recommendfood.batch.service.FoodSearchPreferenceAggregationCoordinator;
import com.recommendfood.batch.service.FoodSearchPreferenceAggregationQualityValidator;
import com.recommendfood.batch.service.FoodSearchPreferenceAggregationService;
import com.recommendfood.batch.service.FoodSearchPreferenceCacheInvalidator;
import com.recommendfood.batch.service.FoodSearchPreferenceConsentCleanupService;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregationRunStatus;
import com.recommendfood.common.domain.searchhistory.FoodSearchSession;

import jakarta.persistence.EntityManagerFactory;

/** 실제 Step 스코프 Reader의 초기화·페이지 조회·종료를 임시 H2 DB로 검증한다. */
@SpringJUnitConfig(FoodSearchPreferenceAggregationJobIntegrationTest.Config.class)
@TestPropertySource(properties = {
        "food-search.preference-aggregation.enabled=true",
        "food-search.preference-aggregation.cron=0 0 5 * * *",
        "food-search.preference-aggregation.member-chunk-size=2",
        "food-search.preference-aggregation.food-base-score=4",
        "food-search.preference-aggregation.cuisine-type-base-score=3",
        "food-search.preference-aggregation.category-base-score=2",
        "food-search.preference-aggregation.tag-base-score=1",
        "food-search.preference-aggregation.half-life=30d",
        "food-search.preference-aggregation.lookback-period=90d",
        "food-search.preference-aggregation.policy-version=v1",
        "food-search.preference-aggregation.repeat-decay.window=1d",
        "food-search.preference-aggregation.repeat-decay.rate=0.5",
        "food-search.preference-aggregation.behavior-weight.search-selection-weight=6",
        "food-search.preference-aggregation.behavior-weight.recommendation-selection-weight=8",
        "food-search.preference-aggregation.quality.enabled=true",
        "food-search.preference-aggregation.quality.minimum-member-coverage=0.9",
        "food-search.preference-aggregation.quality.fail-on-violation=true",
        "food-search.history-usage-consent.policy-version=privacy-v1"
})
class FoodSearchPreferenceAggregationJobIntegrationTest {

    private static final Instant CALCULATED_AT = Instant.parse("2026-11-28T05:00:00Z");

    @Autowired private JobLauncher launcher;
    @Autowired @Qualifier("foodSearchPreferenceAggregationJob") private Job job;
    @Autowired private FoodSearchSessionBatchRepository sessions;
    @Autowired private FoodSearchPreferenceAggregateRepository aggregates;
    @Autowired private FoodSearchPreferenceAggregationRunRepository runs;
    @Autowired private DataSource dataSource;
    @Autowired private FoodSearchPreferenceCacheInvalidator invalidator;
    @MockitoSpyBean private FoodSearchPreferenceAggregationCoordinator coordinator;

    @BeforeEach
    void clearBusinessData() {
        aggregates.deleteAllInBatch();
        sessions.deleteAllInBatch();
        runs.deleteAllInBatch();
        new JdbcTemplate(dataSource).update("delete from member_history_usage_consents");
        reset(invalidator);
    }

    @DisplayName("집계 대상이 없어도 Reader를 열고 닫아 Job을 정상 완료한다")
    @Test
    void completesWithoutSearchHistory() throws Exception {
        var execution = launch("empty", CALCULATED_AT);

        assertCompleted(execution, 0);
        assertThat(aggregates.count()).isZero();
        assertRunStatus(CALCULATED_AT, FoodSearchPreferenceAggregationRunStatus.COMPLETED);
        verifyNoInteractions(invalidator);
    }

    @DisplayName("여러 페이지의 동의 회원을 중복 없이 집계하고 대상 밖 회원을 제외한다")
    @Test
    void aggregatesEligibleMembersAcrossPages() throws Exception {
        for (int index = 1; index <= 3; index++) {
            addMember(index, "CONSENTED", "privacy-v1", CALCULATED_AT.minusSeconds(60));
        }
        addSession(new UUID(0, 1), CALCULATED_AT.minusSeconds(120));
        addMember(4, "WITHDRAWN", "privacy-v1", CALCULATED_AT.minusSeconds(60));
        addMember(5, "CONSENTED", "privacy-v0", CALCULATED_AT.minusSeconds(60));
        addMember(6, "CONSENTED", "privacy-v1", CALCULATED_AT.minusSeconds(91L * 86400));

        var execution = launch("paging", CALCULATED_AT);

        assertCompleted(execution, 3);
        assertThat(aggregates.findAll()).hasSize(9).allSatisfy(aggregate -> {
            assertThat(aggregate.getMemberId()).isIn(new UUID(0, 1), new UUID(0, 2), new UUID(0, 3));
            assertThat(aggregate.getScore()).isPositive();
            assertThat(aggregate.getCalculatedAt()).isEqualTo(CALCULATED_AT);
        });
        for (int index = 1; index <= 3; index++) {
            verify(invalidator).invalidate(new UUID(0, index), "v1");
        }
        assertRunStatus(CALCULATED_AT, FoodSearchPreferenceAggregationRunStatus.COMPLETED);
    }

    @DisplayName("다음 Job 실행에서도 Reader를 새로 열고 기존 집계를 중복 없이 교체한다")
    @Test
    void opensNewReaderForNextExecution() throws Exception {
        addMember(1, "CONSENTED", "privacy-v1", CALCULATED_AT.minusSeconds(60));
        assertCompleted(launch("repeat", CALCULATED_AT), 1);
        Instant next = CALCULATED_AT.plusSeconds(3600);

        assertCompleted(launch("repeat", next), 1);

        assertThat(aggregates.findAll()).hasSize(3).allSatisfy(aggregate ->
                assertThat(aggregate.getCalculatedAt()).isEqualTo(next));
        assertRunStatus(next, FoodSearchPreferenceAggregationRunStatus.COMPLETED);
    }

    @DisplayName("쓰기 실패 후에도 Reader가 종료되고 새 Job에서 다시 집계할 수 있다")
    @Test
    void canRunAgainAfterWriterFailure() throws Exception {
        UUID memberId = addMember(1, "CONSENTED", "privacy-v1", CALCULATED_AT.minusSeconds(60));
        doThrow(new IllegalStateException("synthetic writer failure"))
                .when(coordinator).aggregateAndInvalidate(memberId, CALCULATED_AT);

        var failed = launch("writer-failure", CALCULATED_AT);

        assertThat(failed.getStatus()).isEqualTo(BatchStatus.FAILED);
        var step = aggregationStep(failed);
        assertThat(step.getRollbackCount()).isEqualTo(1);
        assertThat(step.getFailureExceptions()).anySatisfy(error ->
                assertThat(error).isInstanceOf(IllegalStateException.class)
                        .hasMessage("synthetic writer failure"));
        assertThat(aggregates.count()).isZero();
        assertRunStatus(CALCULATED_AT, FoodSearchPreferenceAggregationRunStatus.FAILED);
        doCallRealMethod().when(coordinator).aggregateAndInvalidate(memberId, CALCULATED_AT);

        assertCompleted(launch("recovered", CALCULATED_AT), 1);
        assertThat(aggregates.count()).isEqualTo(3);
        assertRunStatus(CALCULATED_AT, FoodSearchPreferenceAggregationRunStatus.COMPLETED);
    }

    @Test
    @DisplayName("chunk 실패 이전 회원 커밋을 보존하고 같은 Job 재시작은 새 Step에 처리량을 기록한다")
    void preservesPartialCountsAndSeparatesRestart() throws Exception {
        addMember(1, "CONSENTED", "privacy-v1", CALCULATED_AT.minusSeconds(60));
        UUID second = addMember(2, "CONSENTED", "privacy-v1", CALCULATED_AT.minusSeconds(60));
        doThrow(new IllegalStateException("synthetic second member failure"))
                .when(coordinator).aggregateAndInvalidate(second, CALCULATED_AT);
        var failed = launch("partial-restart", CALCULATED_AT);
        assertThat(failed.getStatus()).isEqualTo(BatchStatus.FAILED);
        assertThat(aggregates.count()).isEqualTo(3);
        var firstStep = aggregationStep(failed);
        assertThat(processingMetrics(firstStep).path("processedMembers").asLong()).isOne();
        assertThat(processingMetrics(firstStep).path("savedAggregates").asLong()).isEqualTo(3);
        doCallRealMethod().when(coordinator).aggregateAndInvalidate(second, CALCULATED_AT);
        var restarted = launch("partial-restart", CALCULATED_AT);
        assertThat(restarted.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(aggregationStep(restarted).getId()).isNotEqualTo(firstStep.getId());
        assertThat(processingMetrics(aggregationStep(restarted)).path("processedMembers").asLong()).isEqualTo(2);
        assertThat(processingMetrics(firstStep).path("processedMembers").asLong()).isOne();
        assertThat(aggregates.count()).isEqualTo(6);
    }

    private com.fasterxml.jackson.databind.JsonNode processingMetrics(StepExecution step) throws Exception {
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(new JdbcTemplate(dataSource).queryForObject(
                "SELECT metrics FROM batch_step_processing_results WHERE step_execution_id=?", String.class, step.getId()));
    }

    private JobExecution launch(String scenario, Instant calculatedAt) throws Exception {
        return launcher.run(job, new JobParametersBuilder()
                .addString("scenario", scenario)
                .addString("calculatedAt", calculatedAt.toString())
                .toJobParameters());
    }

    private StepExecution aggregationStep(JobExecution execution) {
        return execution.getStepExecutions().stream()
                .filter(step -> step.getStepName().equals("foodSearchPreferenceAggregationStep"))
                .findFirst().orElseThrow();
    }

    private void assertCompleted(JobExecution execution, long members) throws Exception {
        assertThat(execution.getAllFailureExceptions()).isEmpty();
        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(execution.getStepExecutions()).hasSize(2).allSatisfy(step ->
                assertThat(step.getStatus()).isEqualTo(BatchStatus.COMPLETED));
        var aggregation = aggregationStep(execution);
        assertThat(aggregation.getReadCount()).isEqualTo(members);
        assertThat(aggregation.getWriteCount()).isEqualTo(members);
        assertThat(aggregation.getRollbackCount()).isZero();
        assertThat(processingMetrics(aggregation).path("processedMembers").asLong()).isEqualTo(members);
        assertThat(new JdbcTemplate(dataSource).queryForObject(
                "SELECT recording_status FROM batch_step_processing_results WHERE step_execution_id=?",
                String.class, aggregation.getId())).isEqualTo("COMPLETE");
    }

    private void assertRunStatus(Instant calculatedAt, FoodSearchPreferenceAggregationRunStatus status) {
        assertThat(runs.findByPolicyVersionAndCalculatedAt("v1", calculatedAt))
                .hasValueSatisfying(run -> assertThat(run.getStatus()).isEqualTo(status));
    }

    private UUID addMember(int number, String state, String policy, Instant searchedAt) {
        UUID memberId = new UUID(0, number);
        new JdbcTemplate(dataSource).update(
                "insert into member_history_usage_consents (member_id, state, policy_version) values (?, ?, ?)",
                ByteBuffer.allocate(16).putLong(memberId.getMostSignificantBits())
                        .putLong(memberId.getLeastSignificantBits()).array(), state, policy);
        addSession(memberId, searchedAt);
        return memberId;
    }

    private void addSession(UUID memberId, Instant searchedAt) {
        sessions.saveAndFlush(FoodSearchSession.create(memberId, "라멘",
                List.of("JP"), List.of("NOODLE"), List.of("HOT"), 1, searchedAt));
    }

    @Configuration
    @EnableBatchProcessing
    @EnableTransactionManagement
    @EnableJpaRepositories(basePackageClasses = FoodSearchSessionBatchRepository.class)
    @Import({FoodSearchPreferenceAggregationBatchConfig.class,
            FoodSearchPreferenceAggregationService.class,
            FoodSearchPreferenceAggregationCoordinator.class,
            FoodSearchPreferenceConsentCleanupService.class,
            FoodSearchPreferenceAggregationQualityValidator.class})
    static class Config {
        @Bean DataSource dataSource() {
            return new EmbeddedDatabaseBuilder().generateUniqueName(true)
                    .setType(EmbeddedDatabaseType.H2)
                    .addScript("org/springframework/batch/core/schema-h2.sql")
                    .addScript("processing-results-h2.sql").build();
        }

        @Bean com.recommendfood.batch.service.BatchProcessingRecorder processingRecorder(
                DataSource dataSource, JpaTransactionManager transactionManager, Clock clock) {
            return new com.recommendfood.batch.service.BatchProcessingRecorder(
                    new JdbcTemplate(dataSource), new com.fasterxml.jackson.databind.ObjectMapper(), transactionManager, clock);
        }

        @Bean LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource dataSource) {
            var factory = new LocalContainerEntityManagerFactoryBean();
            factory.setDataSource(dataSource);
            factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            factory.setPackagesToScan("com.recommendfood.common.domain", "com.recommendfood.batch.entity");
            factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "create-drop",
                    "hibernate.jdbc.time_zone", "UTC"));
            return factory;
        }

        @Bean JpaTransactionManager transactionManager(EntityManagerFactory factory) {
            return new JpaTransactionManager(factory);
        }

        @Bean FoodSearchPreferenceCacheInvalidator invalidator() {
            return mock(FoodSearchPreferenceCacheInvalidator.class);
        }

        @Bean @Primary Clock testClock() {
            return Clock.fixed(CALCULATED_AT.plusSeconds(7200), ZoneOffset.UTC);
        }
    }
}
