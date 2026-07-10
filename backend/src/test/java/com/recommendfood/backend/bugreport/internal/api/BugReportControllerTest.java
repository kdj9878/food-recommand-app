package com.recommendfood.backend.bugreport.internal.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.recommendfood.backend.bugreport.internal.application.BugReportService;
import com.recommendfood.backend.bugreport.internal.records.BugReportRequest;
import com.recommendfood.backend.bugreport.internal.records.BugReportResponse;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BugReportControllerTest {

    private final BugReportService bugReportService = mock(BugReportService.class);
    private final BugReportController controller = new BugReportController(bugReportService);

    @DisplayName("버그 리포트 접수를 서비스에 위임하고 응답을 반환한다")
    @Test
    void submitDelegatesToService() {
        BugReportRequest request = new BugReportRequest(
                "iPhone 15",
                "2026-07-10T10:00:00+09:00",
                "앱이 종료됨",
                "추천 화면 진입"
        );
        BugReportResponse response = new BugReportResponse(1L, "소중한 제보 감사합니다.", Instant.parse("2026-07-10T01:00:00Z"));
        given(bugReportService.submit(request)).willReturn(response);

        BugReportResponse result = controller.submit(request);

        assertThat(result).isSameAs(response);
    }
}
