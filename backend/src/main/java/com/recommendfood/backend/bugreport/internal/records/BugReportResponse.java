package com.recommendfood.backend.bugreport.internal.records;

import java.time.Instant;

public record BugReportResponse(long id, String message, Instant receivedAt) {

}
