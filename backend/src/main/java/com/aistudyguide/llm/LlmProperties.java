package com.aistudyguide.llm;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * Cấu hình OpenRouter. Mọi giá trị đều có default nên ứng dụng khởi động được khi key/model rỗng
 * (PROJECT.md §17.3). Không bao giờ log hoặc trả {@code apiKey} ra API.
 *
 * @param providerDataCollection gửi kèm {@code provider.data_collection} cho OpenRouter: {@code deny} (mặc định)
 *                               chỉ định tuyến tới provider không lưu/không huấn luyện trên dữ liệu.
 */
@ConfigurationProperties(prefix = "app.llm")
public record LlmProperties(
        String apiKey,
        String model,
        String baseUrl,
        int requestTimeoutSeconds,
        int maxOutputTokens,
        int maxRequestsPerUserPerDay,
        String providerDataCollection) {

    public LlmProperties {
        baseUrl = StringUtils.hasText(baseUrl) ? baseUrl.replaceAll("/+$", "") : "https://openrouter.ai/api/v1";
        providerDataCollection = StringUtils.hasText(providerDataCollection) ? providerDataCollection : "deny";
    }

    public boolean isConfigured() {
        return StringUtils.hasText(apiKey) && StringUtils.hasText(model);
    }

    @Override
    public String toString() {
        return "LlmProperties[model=" + model + ", baseUrl=" + baseUrl + ", apiKey=" + (StringUtils.hasText(apiKey) ? "***" : "") + "]";
    }
}
