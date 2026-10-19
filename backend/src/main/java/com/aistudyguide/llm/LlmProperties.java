package com.aistudyguide.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * Cấu hình OpenRouter. Mọi giá trị đều có default nên ứng dụng khởi động được khi key/model rỗng
 * (PROJECT.md §17.3). Không bao giờ log hoặc trả {@code apiKey} ra API.
 */
@ConfigurationProperties(prefix = "app.llm")
public record LlmProperties(
        String apiKey,
        String model,
        String baseUrl,
        int requestTimeoutSeconds,
        int maxOutputTokens,
        int maxRequestsPerUserPerDay) {

    public boolean isConfigured() {
        return StringUtils.hasText(apiKey) && StringUtils.hasText(model);
    }

    @Override
    public String toString() {
        return "LlmProperties[model=" + model + ", baseUrl=" + baseUrl + ", apiKey=" + (StringUtils.hasText(apiKey) ? "***" : "") + "]";
    }
}
