package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.scheduling.support.SimpleTriggerContext;

/** 실제 cron 설정과 Scheduler 시간대가 기본 실행 시간을 한국시간으로 해석하는지 검증한다. */
class BatchScheduleTimeZoneTest {

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"false,,false", "true,,true", "true,false,false"})
    void enablesScreeningOnlyInProductionUnlessExplicitlyDisabled(
            boolean production, String override, boolean expected) {
        var yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(production
                ? new ClassPathResource[]{new ClassPathResource("application.yml"),
                        new ClassPathResource("application-prod.yml")}
                : new ClassPathResource[]{new ClassPathResource("application.yml")});
        var sources = new MutablePropertySources();
        if (override != null) {
            sources.addFirst(new org.springframework.core.env.MapPropertySource("override",
                    java.util.Map.of("MUKBANG_METADATA_REFRESH_ENABLED", override)));
        }
        sources.addLast(new PropertiesPropertySource("application", yaml.getObject()));
        var resolver = new PropertySourcesPropertyResolver(sources);
        assertThat(resolver.getProperty("mukbang.metadata-refresh.enabled", Boolean.class)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{0}: 한국시간 {1}, 기본 시계 {2}")
    @MethodSource("schedules")
    void schedulesAtKoreanTimeRegardlessOfDefaultClockZone(
            Class<?> schedulerType, String expectedTime, String clockZone
    ) {
        var scheduled = Arrays.stream(schedulerType.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(Scheduled.class))
                .findFirst().orElseThrow().getAnnotation(Scheduled.class);
        assertThat(scheduled.zone()).isEqualTo("Asia/Seoul");

        var yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yml"));
        var sources = new MutablePropertySources();
        sources.addLast(new PropertiesPropertySource("application", yaml.getObject()));
        var resolver = new PropertySourcesPropertyResolver(sources);
        String cron = resolver.resolveRequiredPlaceholders(scheduled.cron());
        var trigger = new CronTrigger(cron, ZoneId.of(scheduled.zone()));
        var clock = Clock.fixed(Instant.parse("2026-11-29T15:00:00Z"), ZoneId.of(clockZone));

        Instant next = trigger.nextExecution(new SimpleTriggerContext(clock));

        assertThat(next).isEqualTo(LocalDate.of(2026, 11, 30)
                .atTime(LocalTime.parse(expectedTime)).atZone(ZoneId.of("Asia/Seoul")).toInstant());
    }

    private static Stream<Arguments> schedules() {
        Object[][] schedules = {
                {MukbangMetadataRefreshScheduler.class, "02:00"},
                {MukbangVideoCollectionScheduler.class, "03:00"},
                {MukbangSearchResultRetentionScheduler.class, "04:00"},
                {FoodSearchPreferenceAggregationScheduler.class, "05:00"},
                {FoodRecommendationQualityAggregationScheduler.class, "05:30"},
                {FoodSearchHistoryRetentionScheduler.class, "06:00"},
                {FoodRecommendationQualityRetentionScheduler.class, "06:30"},
                {MemberTombstoneRetentionScheduler.class, "07:00"},
                {MemberRefreshTokenRetentionScheduler.class, "07:30"},
                {AppleTokenRevocationScheduler.class, "00:01"},
                {AppleCredentialReencryptionScheduler.class, "00:05"}
        };
        return Arrays.stream(schedules).flatMap(schedule ->
                Stream.of("UTC", "Asia/Seoul", "America/New_York")
                        .map(zone -> Arguments.of(schedule[0], schedule[1], zone)));
    }
}
