package com.aistudyguide.llm;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Kiểm tra model đã cấu hình có nhận ảnh hay không, dựa trên {@code GET /models}
 * ({@code architecture.input_modalities}). Không phải model nào cũng có vision (PROJECT.md §8).
 * Kết quả được cache; nếu không tra được thì trả "không rõ" và vẫn thử gọi.
 */
@Component
public class ModelCapabilities {

    private static final Logger log = LoggerFactory.getLogger(ModelCapabilities.class);
    private static final Duration TTL = Duration.ofHours(6);

    private record Cached(String model, Optional<Boolean> vision, Instant at) {
    }

    private final LlmProperties properties;
    private final OpenAiCompatibleHttp http;
    private volatile Cached cached;

    public ModelCapabilities(LlmProperties properties, OpenAiCompatibleHttp http) {
        this.properties = properties;
        this.http = http;
    }

    /** {@code Optional.empty()} = không xác định được. */
    public Optional<Boolean> supportsImageInput() {
        if (!properties.isConfigured()) {
            return Optional.of(false);
        }
        Cached c = cached;
        if (c != null && c.model().equals(properties.model()) && c.at().plus(TTL).isAfter(Instant.now())) {
            return c.vision();
        }
        Optional<Boolean> vision = lookup();
        cached = new Cached(properties.model(), vision, Instant.now());
        return vision;
    }

    private Optional<Boolean> lookup() {
        try {
            JsonNode json = http.getJson(properties.baseUrl(), properties.apiKey(), "/models", Duration.ofSeconds(15));
            for (JsonNode m : json.path("data")) {
                if (properties.model().equals(m.path("id").asText())) {
                    for (JsonNode modality : m.path("architecture").path("input_modalities")) {
                        if ("image".equalsIgnoreCase(modality.asText())) {
                            return Optional.of(true);
                        }
                    }
                    return Optional.of(false);
                }
            }
            log.warn("Configured model not found in /models listing");
            return Optional.empty();
        } catch (LlmException e) {
            log.warn("Could not read model capabilities: {}", e.getKind());
            return Optional.empty();
        }
    }
}
