package com.recommendfood.backend.common.api;

import java.time.Instant;
import java.util.List;

public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        List<FieldErrorResponse> fields
) {

    public static ApiErrorResponse of(int status, String error, String message) {
        return new ApiErrorResponse(Instant.now(), status, error, message, List.of());
    }

    public static ApiErrorResponse of(
            int status,
            String error,
            String message,
            List<FieldErrorResponse> fields
    ) {
        return new ApiErrorResponse(Instant.now(), status, error, message, fields);
    }
}
