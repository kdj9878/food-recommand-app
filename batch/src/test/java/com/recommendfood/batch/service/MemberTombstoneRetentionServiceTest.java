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

import com.recommendfood.batch.config.MemberTombstoneRetentionProperties;

@ExtendWith(OutputCaptureExtension.class)
class MemberTombstoneRetentionServiceTest {

    private static final Instant REQUESTED_AT = Instant.parse(
            "2026-08-11T00:00:00Z"
    );

    @DisplayName("90일 경과 tombstone을 마지막 chunk까지 반복 삭제한다")
    @Test
    void deletesExpiredTombstonesUntilLastChunk() {
        MemberTombstoneRetentionChunkService chunkService = mock(
                MemberTombstoneRetentionChunkService.class
        );
        MemberTombstoneRetentionService service = new MemberTombstoneRetentionService(
                new MemberTombstoneRetentionProperties(
                        true,
                        "0 0 7 * * *",
                        Duration.ofDays(90),
                        2
                ),
                chunkService
        );
        Instant cutoff = REQUESTED_AT.minus(Duration.ofDays(90));
        when(chunkService.deleteChunk(cutoff, 2)).thenReturn(2, 2, 1);

        int deleted = service.retain(REQUESTED_AT);

        assertThat(deleted).isEqualTo(5);
        verify(chunkService, times(3)).deleteChunk(cutoff, 2);
    }

    @DisplayName("삭제 대상이 없으면 정상 무삭제 로그를 남긴다")
    @Test
    void logsWhenNoTombstoneNeedsDeletion(CapturedOutput output) {
        MemberTombstoneRetentionChunkService chunkService = mock(
                MemberTombstoneRetentionChunkService.class
        );
        MemberTombstoneRetentionService service = new MemberTombstoneRetentionService(
                new MemberTombstoneRetentionProperties(
                        true,
                        "0 0 7 * * *",
                        Duration.ofDays(90),
                        100
                ),
                chunkService
        );
        Instant cutoff = REQUESTED_AT.minus(Duration.ofDays(90));
        when(chunkService.deleteChunk(cutoff, 100)).thenReturn(0);

        assertThat(service.retain(REQUESTED_AT)).isZero();
        assertThat(output).contains(
                "물리 삭제할 탈퇴 회원 tombstone이 없습니다. cutoff=" + cutoff
        );
        verify(chunkService).deleteChunk(cutoff, 100);
    }
}
