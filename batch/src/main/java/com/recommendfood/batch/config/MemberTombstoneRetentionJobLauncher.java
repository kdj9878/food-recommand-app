package com.recommendfood.batch.config;

import java.time.Clock;
import java.time.Instant;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * 탈퇴 회원 tombstone 보존 Job을 실행한다.
 */
@Component
class MemberTombstoneRetentionJobLauncher {

    private final JobLauncher jobLauncher;
    private final JobExplorer jobExplorer;
    private final Job job;
    private final Clock clock = Clock.systemUTC();

    MemberTombstoneRetentionJobLauncher(
            JobLauncher jobLauncher,
            JobExplorer jobExplorer,
            @Qualifier("memberTombstoneRetentionJob") Job job
    ) {
        this.jobLauncher = jobLauncher;
        this.jobExplorer = jobExplorer;
        this.job = job;
    }

    void run(String trigger) throws Exception {
        if (!jobExplorer.findRunningJobExecutions(job.getName()).isEmpty()) {
            // 동일 Job의 중복 물리 삭제 실행 방지
            return;
        }
        Instant requestedAt = Instant.now(clock);
        jobLauncher.run(job, new JobParametersBuilder()
                .addString("trigger", trigger)
                .addString("requestedAt", requestedAt.toString())
                .toJobParameters());
    }
}
