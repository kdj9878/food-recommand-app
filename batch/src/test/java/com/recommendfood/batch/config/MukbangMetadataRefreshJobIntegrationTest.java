package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.recommendfood.batch.repository.MukbangVideoRepository;
import com.recommendfood.batch.service.MukbangMetadataRefreshService;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.*;
import org.springframework.batch.core.configuration.annotation.EnableBatchProcessing;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.embedded.*;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@SpringJUnitConfig(MukbangMetadataRefreshJobIntegrationTest.Config.class)
@TestPropertySource(properties = "mukbang.metadata-refresh.max-batches=2")
@org.springframework.test.annotation.DirtiesContext(classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class MukbangMetadataRefreshJobIntegrationTest {
    @Autowired JobLauncher launcher;
    @Autowired @Qualifier("mukbangMetadataRefreshJob") Job job;
    @Autowired MukbangMetadataRefreshService service;
    @Autowired MukbangVideoRepository videos;
    @Autowired org.springframework.batch.core.explore.JobExplorer explorer;

    @BeforeEach void resetMocks() { reset(service, videos); }

    JobParameters parameters(String name) {
        return new JobParametersBuilder().addString("case", name).toJobParameters();
    }

    @Test
    void scheduledRunsResumeCursorAndStartNewCycleAfterReachingSnapshotEnd() throws Exception {
        when(videos.maximumId()).thenReturn(120L);
        when(service.refresh(0, 120)).thenReturn(new MukbangMetadataRefreshService.Result(50, 50));
        when(service.refresh(50, 120)).thenReturn(new MukbangMetadataRefreshService.Result(50, 100));
        when(service.refresh(100, 120)).thenReturn(new MukbangMetadataRefreshService.Result(20, 120));
        var scheduler = new MukbangMetadataRefreshScheduler(explorer, launcher, job);
        scheduler.run();
        scheduler.run();
        scheduler.run();
        verify(service, times(2)).refresh(0, 120);
        verify(service, times(2)).refresh(50, 120);
        verify(service).refresh(100, 120);
        verify(videos, times(2)).maximumId();
    }

    @Test
    void stopsAtQuotaLimitAndPersistsBoundedCursorForNextRun() throws Exception {
        when(videos.maximumId()).thenReturn(120L);
        when(service.refresh(0, 120)).thenReturn(new MukbangMetadataRefreshService.Result(50, 50));
        doReturn(new MukbangMetadataRefreshService.Result(50, 100)).when(service).refresh(50, 120);
        var run = launcher.run(job, parameters("limit"));
        assertThat(run.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        var state = run.getStepExecutions().iterator().next().getExecutionContext();
        assertThat(state.getLong("lastId")).isEqualTo(100);
        assertThat(state.getLong("upperId")).isEqualTo(120);
        verify(videos).maximumId();
        verify(service, times(2)).refresh(anyLong(), anyLong());
    }

    @Test
    void failsWithoutAdvancingCursorAndRestartResumesCommittedPage() throws Exception {
        when(videos.maximumId()).thenReturn(120L);
        when(service.refresh(0, 120)).thenReturn(new MukbangMetadataRefreshService.Result(50, 50));
        when(service.refresh(50, 120)).thenThrow(new IllegalStateException("upstream"));
        var params = parameters("restart");
        var failed = launcher.run(job, params);
        assertThat(failed.getStatus()).isEqualTo(BatchStatus.FAILED);
        doReturn(new MukbangMetadataRefreshService.Result(50, 100)).when(service).refresh(50, 120);
        var resumed = launcher.run(job, params);
        assertThat(resumed.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(resumed.getStepExecutions().iterator().next().getExecutionContext().getLong("lastId"))
                .isEqualTo(100);
        verify(service, times(1)).refresh(0, 120);
    }

    @Test
    void finishesSnapshotWhenItsRemainingRowsWereDeleted() throws Exception {
        when(service.refresh(100, 120)).thenReturn(new MukbangMetadataRefreshService.Result(0, 100));
        var params = new JobParametersBuilder().addString("case", "deleted-tail")
                .addLong("afterId", 100L).addLong("upperId", 120L).toJobParameters();
        var run = launcher.run(job, params);
        assertThat(run.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(run.getStepExecutions().iterator().next().getExecutionContext().getLong("lastId")).isEqualTo(120);
        verifyNoInteractions(videos);
    }

    @Test
    void emptySnapshotFinishesWithoutLoop() throws Exception {
        when(videos.maximumId()).thenReturn(0L);
        when(service.refresh(0, 0)).thenReturn(new MukbangMetadataRefreshService.Result(0, 0));
        assertThat(launcher.run(job, parameters("empty")).getStatus()).isEqualTo(BatchStatus.COMPLETED);
        verify(service).refresh(0, 0);
    }

    @Configuration
    @EnableBatchProcessing
    @Import(MukbangMetadataRefreshConfig.class)
    static class Config {
        @Bean DataSource dataSource() {
            return new EmbeddedDatabaseBuilder().generateUniqueName(true).setType(EmbeddedDatabaseType.H2)
                    .addScript("org/springframework/batch/core/schema-h2.sql").build();
        }
        @Bean DataSourceTransactionManager transactionManager(DataSource source) {
            return new DataSourceTransactionManager(source);
        }
        @Bean MukbangMetadataRefreshService service() { return mock(MukbangMetadataRefreshService.class); }
        @Bean MukbangVideoRepository videos() { return mock(MukbangVideoRepository.class); }
    }
}
