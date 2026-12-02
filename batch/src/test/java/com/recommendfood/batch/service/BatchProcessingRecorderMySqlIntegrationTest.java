package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.scope.context.StepSynchronizationManager;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** 실제 운영 마이그레이션과 MySQL 트랜잭션을 사용하는 처리량 기록 회귀 테스트. */
@Testcontainers
class BatchProcessingRecorderMySqlIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");
    private JdbcTemplate jdbc;
    private TransactionTemplate transaction;
    private BatchProcessingRecorder recorder;
    private StepExecution step;

    @BeforeEach
    void setUp() {
        var source = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbc = new JdbcTemplate(source);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='BATCH_STEP_EXECUTION'", Integer.class) == 0) {
            var directory = "../backend/src/main/resources/db/migration/";
            new ResourceDatabasePopulator(new ClassPathResource("org/springframework/batch/core/schema-mysql.sql"),
                    new FileSystemResource(directory + "V18__create_batch_step_processing_results.sql")).execute(source);
            jdbc.execute("CREATE TABLE processing_test_items (id INT PRIMARY KEY)");
        }
        jdbc.update("DELETE FROM BATCH_STEP_EXECUTION");
        jdbc.update("DELETE FROM BATCH_JOB_EXECUTION");
        jdbc.update("DELETE FROM BATCH_JOB_INSTANCE");
        jdbc.update("DELETE FROM processing_test_items");
        jdbc.update("INSERT INTO BATCH_JOB_INSTANCE VALUES (1,0,'syntheticJob','synthetic')");
        jdbc.update("INSERT INTO BATCH_JOB_EXECUTION (JOB_EXECUTION_ID,VERSION,JOB_INSTANCE_ID,CREATE_TIME) VALUES (1,0,1,'2026-12-01 00:00:00')");
        var manager = new DataSourceTransactionManager(source);
        transaction = new TransactionTemplate(manager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        recorder = new BatchProcessingRecorder(jdbc, new ObjectMapper(), manager, Clock.fixed(NOW, ZoneOffset.UTC));
        step = start(1L, "mukbangSearchResultRetentionStep");
    }

    @AfterEach
    void closeContext() {
        StepSynchronizationManager.close();
    }

    private StepExecution start(long id, String name) {
        jdbc.update("INSERT INTO BATCH_STEP_EXECUTION (STEP_EXECUTION_ID,VERSION,STEP_NAME,JOB_EXECUTION_ID,CREATE_TIME) VALUES (?,0,?,1,'2026-12-01 00:00:00')", id, name);
        var execution = new StepExecution(name, new JobExecution(1L), id);
        StepSynchronizationManager.register(execution);
        recorder.beforeStep(execution);
        return execution;
    }

    private long count(String key) {
        return jdbc.queryForObject("SELECT JSON_EXTRACT(metrics, ?) FROM batch_step_processing_results WHERE step_execution_id=?", Long.class, "$." + key, step.getId());
    }

    private String status() {
        return jdbc.queryForObject("SELECT recording_status FROM batch_step_processing_results WHERE step_execution_id=?", String.class, step.getId());
    }

    @Test
    void commitsDeletionAndCountTogetherAndPreservesEarlierChunkOnFailure() {
        jdbc.update("INSERT INTO processing_test_items VALUES (1),(2)");
        transaction.executeWithoutResult(tx -> {
            int deleted = jdbc.update("DELETE FROM processing_test_items WHERE id=1");
            BatchProcessingRecorder.add(Map.of("deletedResults", (long) deleted));
        });
        transaction.executeWithoutResult(tx -> {
            int deleted = jdbc.update("DELETE FROM processing_test_items WHERE id=2");
            BatchProcessingRecorder.add(Map.of("deletedResults", (long) deleted));
            tx.setRollbackOnly();
        });
        step.setStatus(BatchStatus.FAILED);
        recorder.afterStep(step);
        assertThat(count("deletedResults")).isOne();
        assertThat(jdbc.queryForList("SELECT id FROM processing_test_items", Integer.class)).containsExactly(2);
        assertThat(status()).isEqualTo("RECORDING");
    }

    @Test
    void recordingFailureRollsBackBusinessChange() {
        jdbc.update("INSERT INTO processing_test_items VALUES (1)");
        jdbc.update("DELETE FROM batch_step_processing_results");
        assertThatThrownBy(() -> transaction.executeWithoutResult(tx -> {
            jdbc.update("DELETE FROM processing_test_items");
            BatchProcessingRecorder.add(Map.of("deletedResults", 1L));
        })).isInstanceOf(org.springframework.dao.EmptyResultDataAccessException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM processing_test_items", Integer.class)).isOne();
    }

    @Test
    void completedZeroIsRecordedAndInitializationIsIdempotent() {
        transaction.executeWithoutResult(tx -> BatchProcessingRecorder.add(Map.of("deletedResults", 2L)));
        recorder.beforeStep(step);
        assertThat(count("deletedResults")).isEqualTo(2);
        step.setStatus(BatchStatus.COMPLETED);
        recorder.afterStep(step);
        recorder.afterStep(step);
        assertThat(status()).isEqualTo("COMPLETE");
        StepSynchronizationManager.close();
        step = start(2L, "mukbangSearchResultRetentionStep");
        assertThat(count("deletedResults")).isZero();
        step.setStatus(BatchStatus.COMPLETED);
        recorder.afterStep(step);
        assertThat(status()).isEqualTo("COMPLETE");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM batch_step_processing_results", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT DATE_FORMAT(created_at,'%Y-%m-%d %H:%i:%s') FROM batch_step_processing_results WHERE step_execution_id=2", String.class))
                .isEqualTo("2026-12-01 00:00:00");
    }

    @Test
    void observationSurvivesOuterRollbackWithoutHoldingRowLock() {
        transaction.executeWithoutResult(outer -> {
            BatchProcessingRecorder.observe(Map.of("deletedResults", 3L));
            transaction.executeWithoutResult(inner -> BatchProcessingRecorder.add(Map.of("deletedResults", 2L)));
            outer.setRollbackOnly();
        });
        assertThat(count("deletedResults")).isEqualTo(5);
    }

    @Test
    void concurrentIncrementsDoNotLoseCommittedCounts() throws Exception {
        try (var executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            var tasks = new java.util.ArrayList<java.util.concurrent.Future<?>>();
            for (int worker = 0; worker < 2; worker++) {
                tasks.add(executor.submit(() -> {
                    StepSynchronizationManager.register(step);
                    try {
                        recorder.beforeStep(step);
                        for (int index = 0; index < 5; index++) {
                            transaction.executeWithoutResult(tx -> BatchProcessingRecorder.add(Map.of("deletedResults", 1L)));
                        }
                    } finally {
                        StepSynchronizationManager.close();
                    }
                }));
            }
            for (var task : tasks) {
                task.get(15, java.util.concurrent.TimeUnit.SECONDS);
            }
        }
        assertThat(count("deletedResults")).isEqualTo(10);
    }

    @Test
    void historyChunkServicesRecordEachDeletedEntityTypeSeparately() {
        StepSynchronizationManager.close();
        step = start(2L, "foodSearchHistoryRetentionStep");
        var exposures = mock(com.recommendfood.batch.repository.FoodRecommendationExposureEventRepository.class);
        var selections = mock(com.recommendfood.batch.repository.FoodSelectionEventBatchRepository.class);
        var sessions = mock(com.recommendfood.batch.repository.FoodSearchSessionBatchRepository.class);
        var page = org.springframework.data.domain.PageRequest.of(0, 10);
        var id = new java.util.UUID(0, 1);
        when(exposures.findRetentionIds(NOW, page)).thenReturn(java.util.List.of(id));
        when(selections.findRetentionIds(NOW, page)).thenReturn(java.util.List.of(id, new java.util.UUID(0, 2)));
        when(sessions.findRetentionIds(NOW, page)).thenReturn(java.util.List.of());
        var service = new FoodSearchHistoryRetentionChunkService(exposures, selections, sessions);
        transaction.executeWithoutResult(tx -> {
            assertThat(service.deleteExposureChunk(NOW, 10)).isOne();
            assertThat(service.deleteSelectionChunk(NOW, 10)).isEqualTo(2);
            assertThat(service.deleteSessionChunk(NOW, 10)).isZero();
        });
        assertThat(count("deletedExposures")).isOne();
        assertThat(count("deletedSelections")).isEqualTo(2);
        assertThat(count("deletedSessions")).isZero();
        org.mockito.Mockito.verify(exposures).deleteAllByIdInBatch(java.util.List.of(id));
    }

    @Test
    void appleOutcomesAreRecordedFromActualItemServiceBranches() {
        StepSynchronizationManager.close();
        step = start(2L, "appleTokenRevocationStep");
        var repository = mock(com.recommendfood.batch.repository.AppleTokenRevocationRepository.class);
        var client = mock(com.recommendfood.batch.client.AppleTokenRevocationClient.class);
        var metrics = mock(AppleTokenRevocationMetrics.class);
        String key = "v1=" + java.util.Base64.getEncoder().encodeToString(new byte[32]);
        var properties = new com.recommendfood.batch.config.AppleTokenRevocationProperties(
                true, "0 * * * * *", 20, 2, java.time.Duration.ofMinutes(1), java.time.Duration.ofHours(6),
                "synthetic-app", "synthetic-team", "synthetic-key", "synthetic-private-key", key);
        var service = new AppleTokenRevocationItemService(repository, client, properties, metrics,
                Clock.fixed(NOW, ZoneOffset.UTC));
        var member = new java.util.UUID(0, 1);
        var encrypted = new com.recommendfood.common.security.AppleCredentialCipher("v1", key)
                .encrypt(member, "synthetic-token");
        for (int index = 1; index <= 4; index++) {
            var id = new java.util.UUID(0, index);
            if (index < 4) {
                var task = new com.recommendfood.batch.records.AppleTokenRevocationTask(id, member,
                        encrypted.ciphertext(), encrypted.iv(), encrypted.keyVersion(), "PENDING", index == 3 ? 1 : 0, NOW);
                when(repository.findByIdForUpdate(id)).thenReturn(java.util.Optional.of(task));
            }
            if (index == 2) {
                org.mockito.Mockito.doThrow(new com.recommendfood.batch.client.AppleTokenRevocationException(
                        com.recommendfood.batch.client.AppleTokenRevocationFailureType.APPLE_API_CONNECTION,
                        "synthetic", null)).when(client).revoke("synthetic-token");
            }
            transaction.executeWithoutResult(tx -> service.process(id));
        }
        assertThat(count("succeeded")).isOne();
        assertThat(count("retryScheduled")).isOne();
        assertThat(count("exhausted")).isOne();
        assertThat(count("excluded")).isOne();
        org.mockito.Mockito.verify(repository).deleteById(new java.util.UUID(0, 1));
    }

    @Test
    void appleOrchestratorSeparatesSelectedJobsFromSuccessAndUnexpectedErrors() {
        StepSynchronizationManager.close();
        step = start(2L, "appleTokenRevocationStep");
        var repository = mock(com.recommendfood.batch.repository.AppleTokenRevocationRepository.class);
        var item = mock(AppleTokenRevocationItemService.class);
        var properties = mock(com.recommendfood.batch.config.AppleTokenRevocationProperties.class);
        when(properties.batchSize()).thenReturn(2);
        var first = new java.util.UUID(0, 1);
        var second = new java.util.UUID(0, 2);
        when(repository.findDueJobIds(NOW, 2)).thenReturn(java.util.List.of(first, second));
        var service = new AppleTokenRevocationService(repository, item, properties, mock(AppleTokenRevocationMetrics.class));
        transaction.executeWithoutResult(tx -> assertThat(service.processDueJobs(NOW)).isEqualTo(2));
        assertThat(count("selectedJobs")).isEqualTo(2);
        assertThat(count("succeeded")).isZero();
        org.mockito.Mockito.doThrow(new IllegalStateException("synthetic failure")).when(item).process(first);
        assertThatThrownBy(() -> transaction.executeWithoutResult(tx -> service.processDueJobs(NOW)))
                .hasMessageContaining("failureCount=1");
        assertThat(count("selectedJobs")).isEqualTo(4);
        assertThat(count("executionErrors")).isOne();
        org.mockito.Mockito.verify(item, org.mockito.Mockito.times(2)).process(second);
        when(repository.findDueJobIds(NOW, 2)).thenReturn(java.util.List.of());
        transaction.executeWithoutResult(tx -> assertThat(service.processDueJobs(NOW)).isZero());
        assertThat(count("selectedJobs")).isEqualTo(4);
    }

    @Test
    void selectedFoodsRemainObservableWhenExternalCollectionFailsAndBusinessRollsBack() {
        StepSynchronizationManager.close();
        step = start(2L, "mukbangVideoCollectionStep");
        var foods = mock(com.recommendfood.batch.repository.FoodRepository.class);
        var cursors = mock(com.recommendfood.batch.repository.FoodCollectionCursorRepository.class);
        var youtube = mock(com.recommendfood.batch.client.YoutubeMukbangClient.class);
        var food = com.recommendfood.common.domain.Food.create("synthetic", "synthetic", "KR", "SOUP",
                "synthetic", "synthetic", java.util.List.of("MILD"));
        when(foods.findAllByOrderByCuisineTypeAscIdAsc()).thenReturn(java.util.List.of(food));
        when(cursors.findByCuisineType("KR")).thenReturn(java.util.Optional.of(
                com.recommendfood.batch.entity.FoodCollectionCursor.create("KR")));
        when(youtube.searchVideoIds(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyInt())).thenThrow(new IllegalStateException("synthetic API failure"));
        var properties = new com.recommendfood.batch.config.MukbangCollectionProperties(true, false, "0 0 3 * * *",
                "https://example.invalid", "https://example.invalid/watch?v=", "synthetic-key", "{food}", 10, 1, 101);
        var service = new MukbangCollectionService(properties, youtube, foods,
                mock(com.recommendfood.batch.repository.MukbangVideoRepository.class),
                mock(com.recommendfood.batch.repository.MukbangSearchResultRepository.class), cursors,
                Clock.fixed(NOW, ZoneOffset.UTC));
        assertThatThrownBy(() -> transaction.executeWithoutResult(tx -> service.collect()))
                .hasMessage("synthetic API failure");
        assertThat(count("selectedFoods")).isOne();
        assertThat(count("processedFoods")).isZero();
        assertThat(count("upsertedVideos")).isZero();
    }

    @Test
    void policySkipIsPreservedAndRolledBackSkipIsNotReported() {
        StepSynchronizationManager.close();
        step = start(2L, "foodSearchHistoryRetentionStep");
        transaction.executeWithoutResult(tx -> {
            BatchProcessingRecorder.skipped("AGGREGATION_NOT_COMPLETED");
            tx.setRollbackOnly();
        });
        assertThat(status()).isEqualTo("RECORDING");
        transaction.executeWithoutResult(tx -> BatchProcessingRecorder.skipped("AGGREGATION_NOT_COMPLETED"));
        step.setStatus(BatchStatus.COMPLETED);
        recorder.afterStep(step);
        assertThat(status()).isEqualTo("SKIPPED");
        assertThat(count("deletedSessions")).isZero();
    }

    @Test
    void rejectsUnknownNegativeAndOverflowingMetricsAndMissingTransaction() {
        assertThatThrownBy(() -> BatchProcessingRecorder.add(Map.of("deletedResults", 1L)))
                .isInstanceOf(IllegalStateException.class);
        var nullCount = new java.util.HashMap<String, Long>();
        nullCount.put("deletedResults", null);
        for (var counts : java.util.List.of(Map.of("unknown", 1L), Map.of("deletedResults", -1L), nullCount)) {
            assertThatThrownBy(() -> transaction.executeWithoutResult(tx -> BatchProcessingRecorder.add(counts)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        transaction.executeWithoutResult(tx -> BatchProcessingRecorder.add(Map.of("deletedResults", Long.MAX_VALUE)));
        assertThatThrownBy(() -> transaction.executeWithoutResult(tx -> BatchProcessingRecorder.add(Map.of("deletedResults", 1L))))
                .isInstanceOf(ArithmeticException.class);
        assertThat(count("deletedResults")).isEqualTo(Long.MAX_VALUE);
    }

    @Test
    void failsClosedWhenListenerIsMissingButIgnoresCallsOutsideBatch() {
        StepSynchronizationManager.close();
        BatchProcessingRecorder.add(Map.of("deletedResults", 1L));
        BatchProcessingRecorder.observe(Map.of("deletedResults", 1L));
        BatchProcessingRecorder.skipped("AGGREGATION_NOT_COMPLETED");
        StepSynchronizationManager.register(new StepExecution("unknownStep", new JobExecution(1L), 2L));
        assertThatThrownBy(() -> BatchProcessingRecorder.add(Map.of("deletedResults", 1L)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> recorder.beforeStep(StepSynchronizationManager.getContext().getStepExecution()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void malformedStoredJsonIsNotSilentlyReplacedWithZero() {
        jdbc.update("UPDATE batch_step_processing_results SET metrics='[]'");
        assertThatThrownBy(() -> transaction.executeWithoutResult(tx -> BatchProcessingRecorder.add(Map.of("deletedResults", 1L))))
                .isInstanceOf(IllegalStateException.class).hasMessage("처리량 JSON 해석 실패");
    }

    @Test
    void serializationFailurePreventsInitialization() throws Exception {
        ObjectMapper failingMapper = mock(ObjectMapper.class);
        when(failingMapper.writeValueAsString(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new com.fasterxml.jackson.core.JsonProcessingException("synthetic") {});
        var source = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        var failing = new BatchProcessingRecorder(jdbc, failingMapper, new DataSourceTransactionManager(source),
                Clock.fixed(NOW, ZoneOffset.UTC));
        assertThatThrownBy(() -> failing.beforeStep(step)).isInstanceOf(IllegalStateException.class);
        assertThat(count("deletedResults")).isZero();
    }
}
