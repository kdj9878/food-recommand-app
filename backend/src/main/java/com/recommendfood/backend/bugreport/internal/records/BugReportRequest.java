package com.recommendfood.backend.bugreport.internal.records;

import jakarta.validation.constraints.NotBlank;

public record BugReportRequest(@NotBlank String device,
                               @NotBlank String occurredAt,
                               @NotBlank String issue,
                               @NotBlank String reproductionSteps) {
}
