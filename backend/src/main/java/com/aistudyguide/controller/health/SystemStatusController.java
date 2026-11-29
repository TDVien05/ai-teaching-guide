package com.aistudyguide.controller.health;

import com.aistudyguide.services.llm.LlmAvailability;
import com.aistudyguide.services.retrieval.EmbeddingService;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public system status for the smoke test (PROJECT.md §17.3). Does not reveal keys or model names. */
@RestController
@RequestMapping("/api/v1/system")
public class SystemStatusController {

    private final LlmAvailability llm;
    private final EmbeddingService embeddings;
    private final String language;

    public SystemStatusController(LlmAvailability llm, EmbeddingService embeddings,
                                  @Value("${app.default-locale:vi-VN}") String language) {
        this.llm = llm;
        this.embeddings = embeddings;
        this.language = language;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of("status", "ok", "llmConfigured", llm.isConfigured(),
                "embeddingConfigured", embeddings.isConfigured(), "language", language);
    }
}
