package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MemberTombstoneRetentionPropertiesTest {

    @DisplayName("cron의 앞뒤 공백을 제거한다")
    @Test
    void normalizesCron() {
        MemberTombstoneRetentionProperties properties = properties(
                " 0 0 7 * * * ",
                Duration.ofDays(90),
                100
        );

        assertThat(properties.cron()).isEqualTo("0 0 7 * * *");
    }

    @DisplayName("cron은 필수이다")
    @Test
    void rejectsBlankCron() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> properties(
                        " ",
                        Duration.ofDays(90),
                        100
                ))
                .withMessage("탈퇴 회원 tombstone 보존 cron이 필요합니다.");
    }

    @DisplayName("보존 기간은 0보다 커야 한다")
    @Test
    void rejectsInvalidRetentionPeriod() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> properties(
                        "0 0 7 * * *",
                        Duration.ZERO,
                        100
                ))
                .withMessage("탈퇴 회원 tombstone 보존 기간은 0보다 커야 합니다.");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> properties(
                        "0 0 7 * * *",
                        Duration.ofDays(-1),
                        100
                ))
                .withMessage("탈퇴 회원 tombstone 보존 기간은 0보다 커야 합니다.");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> properties(
                        "0 0 7 * * *",
                        null,
                        100
                ))
                .withMessage("탈퇴 회원 tombstone 보존 기간은 0보다 커야 합니다.");
    }

    @DisplayName("삭제 chunk 크기는 1 이상이어야 한다")
    @Test
    void rejectsInvalidDeleteChunkSize() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> properties(
                        "0 0 7 * * *",
                        Duration.ofDays(90),
                        0
                ))
                .withMessage("탈퇴 회원 tombstone 삭제 chunk 크기는 1 이상이어야 합니다.");
    }

    private MemberTombstoneRetentionProperties properties(
            String cron,
            Duration retentionPeriod,
            int deleteChunkSize
    ) {
        return new MemberTombstoneRetentionProperties(
                true,
                cron,
                retentionPeriod,
                deleteChunkSize
        );
    }
}
