package com.aistudyguide.common.exception;

import com.aistudyguide.common.filter.RequestIdFilter;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Map;

/** Standard error format (PROJECT.md §11): {@code code} for machines, {@code message} in Vietnamese for students. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(String code, String message, String requestId, Map<String, String> fieldErrors) {

    public static ErrorResponse of(String code, String message) {
        return new ErrorResponse(code, message, RequestIdFilter.currentRequestId(), null);
    }
}
