package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.batch.core.launch.JobLauncher;

class AppleCredentialReencryptionJobLauncherTest {
    private static final Instant NOW = Instant.parse("2026-10-22T00:00:00Z");

    @DisplayName("동일 재암호화 Job이 실행 중이면 중복 실행하지 않는다")
    @Test
    void skipsRunningJob() throws Exception {
        JobLauncher jobLauncher = mock(JobLauncher.class);
        JobExplorer jobExplorer = mock(JobExplorer.class);
        Job job = mock(Job.class);
        when(job.getName()).thenReturn("appleCredentialReencryptionJob");
        when(jobExplorer.findRunningJobExecutions(job.getName()))
                .thenReturn(Set.of(mock(JobExecution.class)));
        var launcher = launcher(jobLauncher, jobExplorer, job);

        launcher.run("scheduled");

        verify(jobLauncher, never()).run(eq(job), any());
    }

    @DisplayName("실행 중인 Job이 없으면 UTC 요청 시각으로 재암호화 Job을 시작한다")
    @Test
    void launchesWithRequestedAt() throws Exception {
        JobLauncher jobLauncher = mock(JobLauncher.class);
        JobExplorer jobExplorer = mock(JobExplorer.class);
        Job job = mock(Job.class);
        when(job.getName()).thenReturn("appleCredentialReencryptionJob");
        when(jobExplorer.findRunningJobExecutions(job.getName())).thenReturn(Set.of());
        var launcher = launcher(jobLauncher, jobExplorer, job);
        ArgumentCaptor<JobParameters> parameters = ArgumentCaptor.forClass(JobParameters.class);

        launcher.run("manual");

        verify(jobLauncher).run(eq(job), parameters.capture());
        assertThat(parameters.getValue().getString("trigger")).isEqualTo("manual");
        assertThat(parameters.getValue().getString("requestedAt")).isEqualTo(NOW.toString());
    }

    private AppleCredentialReencryptionJobLauncher launcher(
            JobLauncher jobLauncher,
            JobExplorer jobExplorer,
            Job job
    ) {
        return new AppleCredentialReencryptionJobLauncher(
                jobLauncher,
                jobExplorer,
                job,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }
}
