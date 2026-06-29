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
            log.debug("Mukbang collection batch is disabled.");
            return;
        }

        if (!properties.runOnStartup()) {
            log.info("Mukbang collection startup run is disabled.");
            return;
        }

        jobLauncher.run("startup");
    }
}
