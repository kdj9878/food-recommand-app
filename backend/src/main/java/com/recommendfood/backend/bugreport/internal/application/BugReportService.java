package com.recommendfood.backend.bugreport.internal.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Service;

import com.recommendfood.backend.bugreport.internal.records.BugReportRequest;
import com.recommendfood.backend.bugreport.internal.records.BugReportResponse;

import lombok.extern.slf4j.Slf4j;

/**
 * 버그 리포트를 처리하는 서비스 클래스.
 * <p>
 * 이 서비스는 사용자로부터 전달받은 버그 리포트를 관리하고 처리하며,
 * 고유한 리포트 ID와 접수 시각, 감사 메시지를 포함한 결과를 반환한다.
 *
 */
@Slf4j
@Service
public class BugReportService {

    private final AtomicLong idGenerator = new AtomicLong();
    private final List<SubmittedBugReport> reports = new ArrayList<>();

    /**
     * 버그 리포트를 접수하고 고유 ID, 감사 메시지, 접수 시각을 포함한 응답을 반환한다.
     *
     * @param request 버그 리포트 요청 객체로, 문제 발생 기기, 발생 시각, 문제 상세 내용, 재현 방법을 포함한다.
     * @return 버그 리포트 응답 객체로, 생성된 리포트 ID, 응답 메시지, 리포트 접수 시각을 제공한다.
     */
    public BugReportResponse submit(BugReportRequest request) {
        var report = new SubmittedBugReport(
                idGenerator.incrementAndGet(),
                request.device(),
                request.occurredAt(),
                request.issue(),
                request.reproductionSteps(),
                Instant.now()
        );
        reports.add(report);
        log.info("Submitted bug report. reportId={}, device={}, occurredAt={}, issueLength={}, reproductionStepsLength={}",
                report.id(),
                report.device(),
                report.occurredAt(),
                length(report.issue()),
                length(report.reproductionSteps())
        );

        return new BugReportResponse(report.id(), "소중한 제보 감사합니다.", report.receivedAt());
    }

    /**
     * 문자열의 길이를 계산하는 메서드.
     * 주어진 문자열이 <code>null</code>일 경우, 0을 반환한다.
     *
     * @param value 길이를 계산할 문자열. <code>null</code>일 수 있다.
     * @return 문자열의 길이를 반환하며, 문자열이 <code>null</code>일 경우 0을 반환한다.
     */
    private int length(String value) {
        return value == null ? 0 : value.length();
    }

    private record SubmittedBugReport(
            long id,
            String device,
            String occurredAt,
            String issue,
            String reproductionSteps,
            Instant receivedAt
    ) {
    }
}
