package com.recommendfood.batch.client;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.recommendfood.batch.config.AppleTokenRevocationProperties;
import com.recommendfood.common.security.AppleClientSecretGenerator;

/** Batch Apple token 철회용 client secret 생성기 구성. */
@Configuration(proxyBeanMethods = false)
class AppleClientSecretConfiguration {

    @Bean
    AppleClientSecretGenerator appleClientSecretGenerator(AppleTokenRevocationProperties properties) {
        return new AppleClientSecretGenerator(
                properties.clientId(),
                properties.teamId(),
                properties.keyId(),
                properties.privateKey()
        );
    }
}
