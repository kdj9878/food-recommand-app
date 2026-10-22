package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.batch.config.AppleTokenRevocationProperties;
import com.recommendfood.batch.repository.AppleTokenRevocationRepository;

@ExtendWith(MockitoExtension.class)
class AppleTokenRevocationServiceTest {
    private static final Instant NOW = Instant.parse("2026-10-20T00:00:00Z");
    private static final UUID FIRST_JOB_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SECOND_JOB_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Mock AppleTokenRevocationRepository repository;
    @Mock AppleTokenRevocationItemService itemService;
    @Mock AppleTokenRevocationMetrics metrics;

    @DisplayName("한 작업의 예기치 않은 오류가 같은 Job의 다음 작업을 막지 않는다")
    @Test
    void continuesAfterUnexpectedFailure() {
        AppleTokenRevocationProperties properties = new AppleTokenRevocationProperties(
                true,
                "0 * * * * *",
                20,
                10,
                Duration.ofMinutes(1),
                Duration.ofHours(6),
                "client",
                "team",
                "key",
                "private",
                "v1=" + Base64.getEncoder().encodeToString(new byte[32])
        );
        var service = new AppleTokenRevocationService(
                repository, itemService, properties, metrics
        );
        given(repository.findDueJobIds(NOW, properties.batchSize()))
                .willReturn(List.of(FIRST_JOB_ID, SECOND_JOB_ID));
        willThrow(new IllegalStateException("처리 실패"))
                .given(itemService).process(FIRST_JOB_ID);

        assertThatThrownBy(() -> service.processDueJobs(NOW))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("failureCount=1");

        var order = inOrder(itemService);
        order.verify(itemService).process(FIRST_JOB_ID);
        order.verify(itemService).process(SECOND_JOB_ID);
        verify(metrics).executionFailure();
    }
}
