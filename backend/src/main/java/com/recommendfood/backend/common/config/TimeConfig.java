package com.recommendfood.backend.common.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 애플리케이션에서 표준 시간대를 시스템 기본 시간대로 설정하여 관리하기 위한 설정 클래스임.
 *
 * <p>이 클래스는 {@code Clock} 객체를 빈으로 등록하여, 동일한 시간 기준을 사용하는 구성 요소들 간
 * 시간 동기화에 도움을 줌. 기본적으로 UTC(세계 협정 시간) 기준으로 설정됨.</p>
 *
 * <p>{@code Clock} 빈은 애플리케이션 내에서 현재 시간이나 타임스탬프 생성 등에 사용할 수 있음.</p>
 *
 */
@Configuration
public class TimeConfig {
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
