package com.aistudyguide.services.retrieval;

import com.aistudyguide.services.llm.LlmProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * Embedding model (OpenAI-compatible {@code POST /embeddings}, through OpenRouter by default). This model only turns
 * text into vectors for retrieval; it generates no content for students.
 *
 * @param apiKey     empty -> use {@code OPENROUTER_API_KEY}
 * @param baseUrl    empty -> use {@code OPENROUTER_BASE_URL}
 * @param dimensions 0 -> use the model's default dimensions; > 0 -> send the {@code dimensions} parameter (model must support it)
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
