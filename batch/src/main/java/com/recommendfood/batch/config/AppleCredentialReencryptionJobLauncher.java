package com.recommendfood.batch.config;

import java.time.Clock;
import java.time.Instant;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/** Apple credential 재암호화 Job을 실행한다. */
@Component
class AppleCredentialReencryptionJobLauncher {
    private final JobLauncher jobLauncher;
    private final JobExplorer jobExplorer;
    private final Job job;
    private final Clock clock;

    @Autowired
    AppleCredentialReencryptionJobLauncher(
            JobLauncher jobLauncher,
            JobExplorer jobExplorer,
            @Qualifier("appleCredentialReencryptionJob") Job job
    ) {
        this(jobLauncher, jobExplorer, job, Clock.systemUTC());
    }

    AppleCredentialReencryptionJobLauncher(
            JobLauncher jobLauncher,
            JobExplorer jobExplorer,
            Job job,
            Clock clock
    ) {
        this.jobLauncher = jobLauncher;
        this.jobExplorer = jobExplorer;
        this.job = job;
        this.clock = clock;
    }

    /** 실행 중인 동일 Job이 없을 때 새 Job 인스턴스를 시작한다. */
    void run(String trigger) throws Exception {
        if (!jobExplorer.findRunningJobExecutions(job.getName()).isEmpty()) {
            return;
        }
        Instant requestedAt = clock.instant();
        jobLauncher.run(job, new JobParametersBuilder()
                .addString("trigger", trigger)
                .addString("requestedAt", requestedAt.toString())
                .toJobParameters());
    }
}
