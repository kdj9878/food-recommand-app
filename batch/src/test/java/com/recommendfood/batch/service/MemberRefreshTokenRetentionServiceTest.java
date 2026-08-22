package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.recommendfood.batch.config.MemberRefreshTokenRetentionProperties;

@ExtendWith(OutputCaptureExtension.class)
class MemberRefreshTokenRetentionServiceTest {

    private static final Instant REQUESTED_AT = Instant.parse(
            "2026-08-11T00:00:00Z"
    );

    @DisplayName("90일 경과 감사 레코드를 마지막 chunk까지 반복 삭제한다")
    @Test
    void deletesExpiredTokensUntilLastChunk() {
        MemberRefreshTokenRetentionChunkService chunkService = mock(
                MemberRefreshTokenRetentionChunkService.class
        );
        MemberRefreshTokenRetentionService service = service(chunkService, 2);
        Instant cutoff = REQUESTED_AT.minus(Duration.ofDays(90));
        when(chunkService.deleteChunk(cutoff, 2)).thenReturn(2, 2, 1);

        int deleted = service.retain(REQUESTED_AT);

        assertThat(deleted).isEqualTo(5);
        verify(chunkService, times(3)).deleteChunk(cutoff, 2);
    }

    @DisplayName("삭제 대상이 없으면 정상 무삭제 로그를 남긴다")
    @Test
    void logsWhenNoTokenNeedsDeletion(CapturedOutput output) {
        MemberRefreshTokenRetentionChunkService chunkService = mock(
                MemberRefreshTokenRetentionChunkService.class
        );
        MemberRefreshTokenRetentionService service = service(chunkService, 1000);
        Instant cutoff = REQUESTED_AT.minus(Duration.ofDays(90));
        when(chunkService.deleteChunk(cutoff, 1000)).thenReturn(0);

        assertThat(service.retain(REQUESTED_AT)).isZero();
        assertThat(output).contains(
                "물리 삭제할 Refresh Token 감사 레코드가 없습니다. cutoff=" + cutoff
        );
        verify(chunkService).deleteChunk(cutoff, 1000);
    }

    private MemberRefreshTokenRetentionService service(
            MemberRefreshTokenRetentionChunkService chunkService,
            int chunkSize
    ) {
        return new MemberRefreshTokenRetentionService(
                new MemberRefreshTokenRetentionProperties(
                        true,
                        "0 30 7 * * *",
                        Duration.ofDays(90),
                        chunkSize
                ),
                chunkService
        );
    }
}
