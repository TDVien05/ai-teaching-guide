package com.aistudyguide.services.llm;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Checks whether the configured model accepts images, based on {@code GET /models}
 * ({@code architecture.input_modalities}). Not every model has vision (PROJECT.md §8).
 * The result is cached; if it cannot be looked up, returns "unknown" and the call is still attempted.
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

    /** {@code Optional.empty()} = could not be determined. */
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
        log.info("Model capabilities: model={} imageInput={}", properties.model(),
                vision.map(String::valueOf).orElse("unknown"));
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
