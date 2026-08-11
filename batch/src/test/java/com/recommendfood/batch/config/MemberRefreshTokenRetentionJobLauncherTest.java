package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.batch.core.launch.JobLauncher;

class MemberRefreshTokenRetentionJobLauncherTest {

    @DisplayName("동일 Job이 실행 중이면 중복 실행하지 않는다")
    @Test
    void skipsWhenSameJobIsRunning() throws Exception {
        JobLauncher jobLauncher = mock(JobLauncher.class);
        JobExplorer jobExplorer = mock(JobExplorer.class);
        Job job = mock(Job.class);
        when(job.getName()).thenReturn("memberRefreshTokenRetentionJob");
        when(jobExplorer.findRunningJobExecutions(job.getName()))
                .thenReturn(Set.of(mock(JobExecution.class)));
        MemberRefreshTokenRetentionJobLauncher launcher =
                new MemberRefreshTokenRetentionJobLauncher(jobLauncher, jobExplorer, job);

        launcher.run("scheduled");

        verify(jobLauncher, never()).run(eq(job), org.mockito.ArgumentMatchers.any());
    }

    @DisplayName("실행 중인 Job이 없으면 실행 원인과 요청 시각으로 Job을 시작한다")
    @Test
    void launchesWithTriggerAndRequestedAt() throws Exception {
        JobLauncher jobLauncher = mock(JobLauncher.class);
        JobExplorer jobExplorer = mock(JobExplorer.class);
        Job job = mock(Job.class);
        when(job.getName()).thenReturn("memberRefreshTokenRetentionJob");
        when(jobExplorer.findRunningJobExecutions(job.getName())).thenReturn(Set.of());
        MemberRefreshTokenRetentionJobLauncher launcher =
                new MemberRefreshTokenRetentionJobLauncher(jobLauncher, jobExplorer, job);
        ArgumentCaptor<JobParameters> parametersCaptor =
                ArgumentCaptor.forClass(JobParameters.class);

        launcher.run("manual");

        verify(jobLauncher).run(eq(job), parametersCaptor.capture());
        JobParameters parameters = parametersCaptor.getValue();
        assertThat(parameters.getString("trigger")).isEqualTo("manual");
        assertThat(parameters.getString("requestedAt")).isNotBlank();
    }
}
