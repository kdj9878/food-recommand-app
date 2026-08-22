package com.recommendfood.batch.config;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class MukbangVideoCollectionStartupRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(MukbangVideoCollectionStartupRunner.class);

    private final MukbangCollectionProperties properties;
    private final MukbangVideoCollectionJobLauncher jobLauncher;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (!properties.enabled()) {
            log.debug("먹방 수집 배치가 비활성화되어 있습니다.");
            return;
        }

        if (!properties.runOnStartup()) {
            log.info("애플리케이션 시작 시 먹방 수집 실행이 비활성화되어 있습니다.");
            return;
        }

        jobLauncher.run("startup");
    }
}
