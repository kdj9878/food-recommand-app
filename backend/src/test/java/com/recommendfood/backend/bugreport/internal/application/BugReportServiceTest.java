package com.recommendfood.backend.bugreport.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.recommendfood.backend.bugreport.internal.records.BugReportRequest;
import com.recommendfood.backend.bugreport.internal.records.BugReportResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BugReportServiceTest {

    private final BugReportService bugReportService = new BugReportService();

    @DisplayName("버그 리포트를 접수하고 증가하는 ID와 접수 시각을 반환한다")
    @Test
    void submitReturnsResponseWithGeneratedIdAndReceivedAt() {
        BugReportRequest firstRequest = new BugReportRequest(
                "iPhone 15",
                "2026-07-10T10:00:00+09:00",
                "앱이 종료됨",
                "추천 화면 진입"
        );
        BugReportRequest secondRequest = new BugReportRequest(
                "Pixel 9",
                "2026-07-10T11:00:00+09:00",
                "버튼이 동작하지 않음",
                "좋아요 버튼 선택"
        );

        BugReportResponse first = bugReportService.submit(firstRequest);
        BugReportResponse second = bugReportService.submit(secondRequest);

        assertThat(first.id()).isEqualTo(1L);
        assertThat(second.id()).isEqualTo(2L);
        assertThat(first.message()).isEqualTo("소중한 제보 감사합니다.");
        assertThat(first.receivedAt()).isNotNull();
        assertThat(second.receivedAt()).isNotNull();
    }
}
