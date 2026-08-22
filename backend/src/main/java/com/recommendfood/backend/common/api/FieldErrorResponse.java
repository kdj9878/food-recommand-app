package com.recommendfood.backend.common.api;

public record FieldErrorResponse(
        String field,
        String message
) {
}
