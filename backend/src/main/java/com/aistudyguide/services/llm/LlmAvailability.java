package com.aistudyguide.services.llm;

import com.aistudyguide.common.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Shared checkpoint before every AI task. Phase 1 only checks configuration; the OpenRouter gateway
 * (RestClient, retry, quota, usage) is added in Phase 2.
 */
@Component
public class LlmAvailability {

    private final LlmProperties properties;

    public LlmAvailability(LlmProperties properties) {
        this.properties = properties;
    }

    public boolean isConfigured() {
        return properties.isConfigured();
    }

    /** 503 error for AI tasks: {@code LLM_NOT_CONFIGURED} if the key or model is missing, otherwise {@code LLM_NOT_IMPLEMENTED} (Phase 1). */
    public ApiException unavailable() {
        if (!isConfigured()) {
            return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "LLM_NOT_CONFIGURED",
                    "Tính năng AI chưa được cấu hình. Em hãy nhờ người quản trị thiết lập OpenRouter nhé.");
        }
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "LLM_NOT_IMPLEMENTED",
                "Tính năng AI đang được phát triển và sẽ sớm có mặt. Bài của em vẫn được lưu an toàn.");
    }
}
