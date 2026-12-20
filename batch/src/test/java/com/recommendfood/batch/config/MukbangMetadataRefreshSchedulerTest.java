package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.*;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.batch.core.launch.JobLauncher;

class MukbangMetadataRefreshSchedulerTest {
    JobExplorer explorer = mock(JobExplorer.class);
    JobLauncher launcher = mock(JobLauncher.class);
    Job job = mock(Job.class);

    MukbangMetadataRefreshScheduler scheduler() {
        when(job.getName()).thenReturn("mukbangMetadataRefreshJob");
        return new MukbangMetadataRefreshScheduler(explorer, launcher, job);
    }

    @Test
    void skipsWhenAnyExecutionIsRunning() throws Exception {
        var scheduler = scheduler();
        when(explorer.findRunningJobExecutions(job.getName())).thenReturn(Set.of(new JobExecution(1L)));
        scheduler.run();
        verifyNoInteractions(launcher);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value=BatchStatus.class, names={"FAILED", "STOPPED"})
    void restartsFailedOrStoppedInstanceUsingItsOriginalParameters(BatchStatus status) throws Exception {
        var scheduler = scheduler();
        var instance = new JobInstance(1L, job.getName());
        var parameters = new JobParametersBuilder().addString("runId", "previous").toJobParameters();
        var execution = new JobExecution(1L, parameters);
        execution.setStatus(status);
        when(explorer.getJobInstances(job.getName(), 0, 1)).thenReturn(List.of(instance));
        when(explorer.getJobExecutions(instance)).thenReturn(List.of(execution));
        scheduler.run();
        verify(launcher).run(job, parameters);
    }

    @Test
    void requiresOperatorForAbandonedExecution() {
        var scheduler = scheduler();
        var instance = new JobInstance(1L, job.getName());
        var execution = new JobExecution(1L);
        execution.setStatus(BatchStatus.ABANDONED);
        when(explorer.getJobInstances(job.getName(), 0, 1)).thenReturn(List.of(instance));
        when(explorer.getJobExecutions(instance)).thenReturn(List.of(execution));
        assertThatThrownBy(scheduler::run).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(launcher);
    }

    @Test
    void refusesCompletedExecutionWithoutPersistedCursor() {
        var scheduler = scheduler();
        var instance = new JobInstance(1L, job.getName());
        var execution = new JobExecution(1L);
        execution.setStatus(BatchStatus.COMPLETED);
        when(explorer.getJobInstances(job.getName(), 0, 1)).thenReturn(List.of(instance));
        when(explorer.getJobExecutions(instance)).thenReturn(List.of(execution));
        when(explorer.getJobExecution(1L)).thenReturn(execution);
        assertThatThrownBy(scheduler::run).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(launcher);
    }
}
