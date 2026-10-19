package com.aistudyguide.retrieval;

import com.aistudyguide.llm.LlmProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * Model embedding (OpenAI-compatible {@code POST /embeddings}, mặc định qua OpenRouter). Model này chỉ biến văn bản
 * thành vector để truy hồi, không sinh nội dung cho học sinh.
 *
 * @param apiKey     để trống -> dùng {@code OPENROUTER_API_KEY}
 * @param baseUrl    để trống -> dùng {@code OPENROUTER_BASE_URL}
 * @param dimensions 0 -> dùng số chiều mặc định của model; > 0 -> gửi tham số {@code dimensions} (model phải hỗ trợ)
 */
@ConfigurationProperties(prefix = "app.embedding")
public record EmbeddingProperties(
        String apiKey,
        String baseUrl,
        String model,
        int dimensions,
        int batchSize,
        int maxSearchesPerUserPerDay) {

    public EmbeddingProperties {
        batchSize = batchSize <= 0 ? 32 : Math.min(batchSize, 128);
        maxSearchesPerUserPerDay = maxSearchesPerUserPerDay <= 0 ? 200 : maxSearchesPerUserPerDay;
    }

    public String effectiveApiKey(LlmProperties llm) {
        return StringUtils.hasText(apiKey) ? apiKey : llm.apiKey();
    }

    public String effectiveBaseUrl(LlmProperties llm) {
        return (StringUtils.hasText(baseUrl) ? baseUrl : llm.baseUrl()).replaceAll("/+$", "");
    }

    public boolean isConfigured(LlmProperties llm) {
        return StringUtils.hasText(model) && StringUtils.hasText(effectiveApiKey(llm));
    }

    @Override
    public String toString() {
        return "EmbeddingProperties[model=" + model + ", baseUrl=" + baseUrl + ", dimensions=" + dimensions + "]";
    }
}
