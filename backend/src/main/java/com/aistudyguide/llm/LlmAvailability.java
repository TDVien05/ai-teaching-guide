package com.aistudyguide.llm;

import com.aistudyguide.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Điểm kiểm tra chung trước mọi tác vụ AI. Phase 1 chỉ có kiểm tra cấu hình; OpenRouter gateway
 * (RestClient, retry, quota, usage) được thêm ở Phase 2.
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

    /** Lỗi 503 cho tác vụ AI: {@code LLM_NOT_CONFIGURED} nếu thiếu key/model, ngược lại {@code LLM_NOT_IMPLEMENTED} (Phase 1). */
    public ApiException unavailable() {
        if (!isConfigured()) {
            return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "LLM_NOT_CONFIGURED",
                    "Tính năng AI chưa được cấu hình. Em hãy nhờ người quản trị thiết lập OpenRouter nhé.");
        }
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "LLM_NOT_IMPLEMENTED",
                "Tính năng AI đang được phát triển và sẽ sớm có mặt. Bài của em vẫn được lưu an toàn.");
    }
}
