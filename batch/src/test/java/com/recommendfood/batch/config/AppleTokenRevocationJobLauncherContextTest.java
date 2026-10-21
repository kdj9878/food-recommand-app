package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

class AppleTokenRevocationJobLauncherContextTest {

    @DisplayName("Spring 컨텍스트는 운영용 생성자로 Apple 철회 Job 실행기를 생성한다")
    @Test
    void createsLauncherWithOperationalConstructor() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(JobLauncher.class, () -> mock(JobLauncher.class));
            context.registerBean(JobExplorer.class, () -> mock(JobExplorer.class));
            context.registerBean(
                    "appleTokenRevocationJob",
                    Job.class,
                    () -> mock(Job.class)
            );
            context.register(AppleTokenRevocationJobLauncher.class);

            context.refresh();

            assertThat(context.getBean(AppleTokenRevocationJobLauncher.class)).isNotNull();
        }
    }
}
