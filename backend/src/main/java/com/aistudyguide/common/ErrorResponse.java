package com.aistudyguide.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Map;

/**
 * Định dạng lỗi chuẩn (PROJECT.md §11): {@code code} cho máy, {@code message} tiếng Việt cho học sinh.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(String code, String message, String requestId, Map<String, String> fieldErrors) {

    public static ErrorResponse of(String code, String message) {
        return new ErrorResponse(code, message, RequestIdFilter.currentRequestId(), null);
    }
}
