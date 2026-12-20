package com.recommendfood.batch.config;

import java.util.Comparator;
import java.util.UUID;
import org.springframework.batch.core.*;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 운영 Batch의 선택적 재선별 스케줄. 완료한 마지막 커서·상한을 메타데이터 DB에서 복원한다. */
@Component
@ConditionalOnProperty(name = "mukbang.metadata-refresh.enabled", havingValue = "true")
class MukbangMetadataRefreshScheduler {
    private final JobExplorer explorer;
    private final JobLauncher launcher;
    private final Job job;

    MukbangMetadataRefreshScheduler(JobExplorer explorer, JobLauncher launcher,
                                   @Qualifier("mukbangMetadataRefreshJob") Job job) {
        this.explorer = explorer;
        this.launcher = launcher;
        this.job = job;
    }

    @Scheduled(cron = "${mukbang.metadata-refresh.cron:0 0 2 * * *}", zone = "Asia/Seoul")
    void run() throws Exception {
        if (!explorer.findRunningJobExecutions(job.getName()).isEmpty()) {
            return;
        }
        var instances = explorer.getJobInstances(job.getName(), 0, 1);
        JobExecution previous = instances.isEmpty() ? null : explorer.getJobExecutions(instances.getFirst()).stream()
                .max(Comparator.comparing(JobExecution::getId)).orElse(null);
        if (previous != null && previous.isRunning()) {
            return;
        }
        if (previous != null && (previous.getStatus() == BatchStatus.FAILED || previous.getStatus() == BatchStatus.STOPPED)) {
            launcher.run(job, previous.getJobParameters());
            return;
        }
        if (previous != null && previous.getStatus() != BatchStatus.COMPLETED) {
            throw new IllegalStateException("Previous screening execution requires operator inspection.");
        }
        var parameters = new JobParametersBuilder().addString("trigger", "scheduled")
                .addString("runId", UUID.randomUUID().toString());
        if (previous != null) {
            var execution = explorer.getJobExecution(previous.getId());
            if (execution == null || execution.getStepExecutions().isEmpty()) {
                throw new IllegalStateException("Previous screening cursor is missing.");
            }
            var step = execution.getStepExecutions().iterator().next();
            var restored = explorer.getStepExecution(execution.getId(), step.getId());
            if (restored == null || !restored.getExecutionContext().containsKey("lastId")
                    || !restored.getExecutionContext().containsKey("upperId")) {
                throw new IllegalStateException("Previous screening cursor is missing.");
            }
            var state = restored.getExecutionContext();
            long lastId = state.getLong("lastId");
            long upperId = state.getLong("upperId");
            if (lastId < upperId) {
                parameters.addLong("afterId", lastId).addLong("upperId", upperId);
            } else {
                parameters.addLong("afterId", 0L);
            }
        }
        launcher.run(job, parameters.toJobParameters());
    }
}
