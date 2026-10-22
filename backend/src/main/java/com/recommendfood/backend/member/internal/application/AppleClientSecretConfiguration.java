package com.recommendfood.backend.member.internal.application;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.recommendfood.backend.common.SsoProperties;
import com.recommendfood.common.security.AppleClientSecretGenerator;

/** Backend Apple token 교환용 client secret 생성기 구성. */
@Configuration(proxyBeanMethods = false)
class AppleClientSecretConfiguration {

    @Bean
    AppleClientSecretGenerator appleClientSecretGenerator(SsoProperties properties) {
        return new AppleClientSecretGenerator(
                properties.appleClientId(),
                properties.appleTeamId(),
                properties.appleKeyId(),
                properties.applePrivateKey()
        );
    }
}
