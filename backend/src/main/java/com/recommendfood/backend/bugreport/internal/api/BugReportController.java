package com.recommendfood.backend.bugreport.internal.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.recommendfood.backend.bugreport.internal.application.BugReportService;
import com.recommendfood.backend.bugreport.internal.records.BugReportRequest;
import com.recommendfood.backend.bugreport.internal.records.BugReportResponse;

@RestController
@RequestMapping("/api/bug-reports")
@RequiredArgsConstructor
class BugReportController {

    private final BugReportService bugReportService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    BugReportResponse submit(@Valid @RequestBody BugReportRequest request) {
        return bugReportService.submit(request);
    }
}
