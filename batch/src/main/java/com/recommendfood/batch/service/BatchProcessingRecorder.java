package com.recommendfood.batch.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.ExitStatus;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.StepExecutionListener;
import org.springframework.batch.core.scope.context.StepSynchronizationManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 현재 Step의 업무 처리량을 업무 변경과 같은 트랜잭션에 기록한다.
 * <p>Step 밖의 호출은 기록하지 않는다. 독립 트랜잭션에서도 Spring Batch의 현재
 * Step 문맥을 사용하며, 기록 실패는 업무 트랜잭션으로 전파한다.</p>
 */
@Component
public class BatchProcessingRecorder implements StepExecutionListener {
    private static final String ATTRIBUTE = BatchProcessingRecorder.class.getName();
    private static final Map<String, String> KEYS = Map.ofEntries(
            Map.entry("mukbangVideoCollectionStep", "selectedFoods,processedFoods,upsertedVideos"),
            Map.entry("mukbangSearchResultRetentionStep", "deletedResults"),
            Map.entry("foodSearchPreferenceConsentCleanupStep", "cleanedMembers"),
            Map.entry("foodSearchPreferenceAggregationStep", "processedMembers,savedAggregates,consentExcludedMembers"),
            Map.entry("foodRecommendationQualityAggregationStep", "exposures,selections,savedAggregates"),
            Map.entry("foodSearchHistoryRetentionStep", "deletedExposures,deletedSelections,deletedSessions"),
            Map.entry("foodRecommendationQualityRetentionStep", "deletedAggregates"),
            Map.entry("memberTombstoneRetentionStep", "deletedMembers"),
            Map.entry("memberRefreshTokenRetentionStep", "deletedTokens"),
            Map.entry("appleTokenRevocationStep", "selectedJobs,succeeded,retryScheduled,exhausted,excluded,executionErrors"),
            Map.entry("appleCredentialReencryptionStep", "reencryptedCredentials")
    );
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final TransactionTemplate independent;
    private final Clock clock;

    /** JDBC와 업무 트랜잭션 관리자를 사용해 실행 결과 기록기를 구성한다. */
    public BatchProcessingRecorder(JdbcTemplate jdbc, ObjectMapper mapper,
                                   PlatformTransactionManager transactionManager, Clock clock) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.clock = clock;
        independent = new TransactionTemplate(transactionManager);
        independent.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public void beforeStep(StepExecution step) {
        String keys = KEYS.get(step.getStepName());
        if (keys == null) {
            throw new IllegalArgumentException("처리량 정의가 없는 Step");
        }
        Map<String, Long> metrics = new LinkedHashMap<>();
        for (String key : keys.split(",")) {
            metrics.put(key, 0L);
        }
        independent.executeWithoutResult(tx -> jdbc.update("""
                INSERT INTO batch_step_processing_results
                (step_execution_id,recording_status,metrics,created_at,updated_at)
                VALUES (?,'RECORDING',?,?,?)
                ON DUPLICATE KEY UPDATE step_execution_id=step_execution_id
                """, step.getId(), encode(metrics), now(), now()));
        StepSynchronizationManager.getContext().setAttribute(ATTRIBUTE, this);
    }

    @Override
    public ExitStatus afterStep(StepExecution step) {
        if (step.getStatus() == BatchStatus.COMPLETED) {
            independent.executeWithoutResult(tx -> jdbc.update("""
                    UPDATE batch_step_processing_results SET recording_status='COMPLETE',updated_at=?
                    WHERE step_execution_id=? AND recording_status='RECORDING'
                    """, now(), step.getId()));
        }
        return null;
    }

    /**
     * 업무 커밋에 종속되는 건수를 더한다. 롤백되면 건수도 함께 취소된다.
     * @param counts 사전에 정의된 지표와 음수가 아닌 증가량
     */
    public static void add(Map<String, Long> counts) {
        BatchProcessingRecorder recorder = current();
        if (recorder != null) {
            recorder.write(counts);
        }
    }

    /**
     * 조회·예상 밖 오류처럼 업무 롤백과 독립적인 관측 건수를 별도 커밋한다.
     * <p>부모 트랜잭션에서 현재 기록 행을 잠그기 전에 호출해야 한다.</p>
     * @param counts 사전에 정의된 관측 지표와 음수가 아닌 증가량
     */
    public static void observe(Map<String, Long> counts) {
        BatchProcessingRecorder recorder = current();
        if (recorder != null) {
            recorder.independent.executeWithoutResult(tx -> recorder.write(counts));
        }
    }

    /**
     * 현재 업무 트랜잭션에 작업 생략 사유를 기록한다.
     * @param reason 보고서가 해석할 수 있는 생략 사유 코드
     */
    public static void skipped(String reason) {
        BatchProcessingRecorder recorder = current();
        if (recorder != null) {
            recorder.requireTransaction();
            recorder.jdbc.update("""
                    UPDATE batch_step_processing_results
                    SET recording_status='SKIPPED',skip_reason=?,updated_at=? WHERE step_execution_id=?
                    """, reason, recorder.now(), stepId());
        }
    }

    private static BatchProcessingRecorder current() {
        var context = StepSynchronizationManager.getContext();
        if (context == null) {
            return null;
        }
        Object recorder = context.getAttribute(ATTRIBUTE);
        if (!(recorder instanceof BatchProcessingRecorder)) {
            throw new IllegalStateException("Step 처리량 기록기가 초기화되지 않음");
        }
        return (BatchProcessingRecorder) recorder;
    }

    private static Long stepId() {
        return StepSynchronizationManager.getContext().getStepExecution().getId();
    }

    private void write(Map<String, Long> counts) {
        requireTransaction();
        String json = jdbc.queryForObject("""
                SELECT metrics FROM batch_step_processing_results WHERE step_execution_id=? FOR UPDATE
                """, String.class, stepId());
        try {
            Map<String, Long> metrics = mapper.readValue(json, new TypeReference<>() {});
            counts.forEach((key, count) -> {
                if (!metrics.containsKey(key) || count == null || count < 0) {
                    throw new IllegalArgumentException("정의되지 않았거나 유효하지 않은 처리량");
                }
                metrics.put(key, Math.addExact(metrics.get(key), count));
            });
            jdbc.update("UPDATE batch_step_processing_results SET metrics=?,updated_at=? WHERE step_execution_id=?",
                    encode(metrics), now(), stepId());
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("처리량 JSON 해석 실패", exception);
        }
    }

    private void requireTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("처리량 기록에는 업무 트랜잭션 필요");
        }
    }

    private String encode(Map<String, Long> metrics) {
        try {
            return mapper.writeValueAsString(metrics);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("처리량 JSON 생성 실패", exception);
        }
    }

    private LocalDateTime now() {
        // UTC DATETIME 경계에서만 변환해 JDBC·JVM 기본 시간대에 따른 이동 방지
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }
}
