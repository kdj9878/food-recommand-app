package com.recommendfood.batch.config;

import com.recommendfood.batch.repository.MukbangVideoRepository;
import com.recommendfood.batch.service.MukbangMetadataRefreshService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.repeat.RepeatStatus;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/** 기존 영상 재선별 Job. 별도 활성화한 운영 스케줄 또는 수동 시작으로 실행한다. */
@Configuration
public class MukbangMetadataRefreshConfig {
    private static final Logger log = LoggerFactory.getLogger(MukbangMetadataRefreshConfig.class);

    @Bean
    Job mukbangMetadataRefreshJob(JobRepository repository,
                                 @Qualifier("mukbangMetadataRefreshStep") Step step) {
        return new JobBuilder("mukbangMetadataRefreshJob", repository).start(step).build();
    }

    @Bean
    Step mukbangMetadataRefreshStep(JobRepository repository, PlatformTransactionManager transactions,
                                   MukbangMetadataRefreshService service, MukbangVideoRepository videos,
                                   @Value("${mukbang.metadata-refresh.after-id:0}") long afterId,
                                   @Value("${mukbang.metadata-refresh.max-batches:20}") int maxBatches) {
        if (afterId < 0 || maxBatches < 1 || maxBatches > 39) {
            throw new IllegalArgumentException("Metadata refresh requires after-id >= 0 and max-batches 1..39.");
        }
        return new StepBuilder("mukbangMetadataRefreshStep", repository).tasklet((contribution, context) -> {
            var state = context.getStepContext().getStepExecution().getExecutionContext();
            var parameters = context.getStepContext().getStepExecution().getJobParameters();
            Long requestedUpperId = parameters.getLong("upperId");
            Long requestedAfterId = parameters.getLong("afterId");
            long upperId = state.containsKey("upperId") ? state.getLong("upperId")
                    : requestedUpperId != null ? requestedUpperId : videos.maximumId();
            long cursor = state.containsKey("lastId") ? state.getLong("lastId")
                    : requestedAfterId != null ? requestedAfterId : afterId;
            int batches = state.containsKey("batches") ? state.getInt("batches") : 0;
            var result = service.refresh(cursor, upperId);
            long processedThrough = result.count() == 0 ? Math.max(cursor, upperId) : result.lastId();
            state.putLong("upperId", upperId);
            state.putLong("lastId", processedThrough);
            state.putInt("batches", batches + 1);
            log.info("먹방 메타데이터 재조회. rows={}, lastId={}, upperId={}, batches={}",
                    result.count(), processedThrough, upperId, batches + 1);
            return processedThrough >= upperId || batches + 1 >= maxBatches
                    ? RepeatStatus.FINISHED : RepeatStatus.CONTINUABLE;
        }, transactions).build();
    }

    @Bean
    @ConditionalOnProperty(name = "mukbang.metadata-refresh.run-on-startup", havingValue = "true")
    ApplicationRunner mukbangMetadataRefreshRunner(JobLauncher launcher,
                                                  @Qualifier("mukbangMetadataRefreshJob") Job job) {
        return args -> launcher.run(job, new JobParametersBuilder()
                .addString("requestedAt", java.time.Clock.systemUTC().instant().toString()).toJobParameters());
    }
}
