package com.aistudyguide.health;

import com.aistudyguide.llm.LlmAvailability;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Trạng thái hệ thống công khai cho smoke test (PROJECT.md §17.3). Không tiết lộ key hay model.
 */
@RestController
@RequestMapping("/api/v1/system")
public class SystemStatusController {

    private final LlmAvailability llm;
    private final String language;

    public SystemStatusController(LlmAvailability llm, @Value("${app.default-locale:vi-VN}") String language) {
        this.llm = llm;
        this.language = language;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of("status", "ok", "llmConfigured", llm.isConfigured(), "language", language);
    }
}
