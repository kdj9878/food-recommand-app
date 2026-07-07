package com.recommendfood.batch.config;

import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * Mukbang 동영상 수집 배치 작업을 실행하는 클래스.
 *
 * <p>이 클래스는 Spring Batch의 {@link JobLauncher}를 사용하여
 * {@code mukbangVideoCollectionJob}을 실행한다. 배치 작업 실행 시 사용되는
 * 추가 파라미터를 설정하며, 유튜브 API를 통해 Mukbang 동영상을 수집한다.</p>
 */
@Component
class MukbangVideoCollectionJobLauncher {

    private static final Logger log = LoggerFactory.getLogger(MukbangVideoCollectionJobLauncher.class);

    private final JobLauncher jobLauncher;
    private final Job mukbangVideoCollectionJob;

    MukbangVideoCollectionJobLauncher(
            JobLauncher jobLauncher,
            @Qualifier("mukbangVideoCollectionJob") Job mukbangVideoCollectionJob
    ) {
        this.jobLauncher = jobLauncher;
        this.mukbangVideoCollectionJob = mukbangVideoCollectionJob;
    }

    void run(String trigger) throws Exception {
        String requestedAt = Instant.now().toString();
        JobParameters jobParameters = new JobParametersBuilder()
                .addString("trigger", trigger)
                .addString("requestedAt", requestedAt)
                .toJobParameters();

        log.info("Launching mukbang video collection job. trigger={}, requestedAt={}", trigger, requestedAt);
        jobLauncher.run(mukbangVideoCollectionJob, jobParameters);
    }
}
