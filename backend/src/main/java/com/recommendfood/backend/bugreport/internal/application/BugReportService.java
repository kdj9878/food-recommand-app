package com.recommendfood.backend.bugreport.internal.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Service;

import com.recommendfood.backend.bugreport.internal.records.BugReportRequest;
import com.recommendfood.backend.bugreport.internal.records.BugReportResponse;

@Service
public class BugReportService {

    private final AtomicLong idGenerator = new AtomicLong();
    private final List<SubmittedBugReport> reports = new ArrayList<>();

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

        return new BugReportResponse(report.id(), "소중한 제보 감사합니다.", report.receivedAt());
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
