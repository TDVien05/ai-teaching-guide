package com.aistudyguide.services.llm;

import com.aistudyguide.entity.llm.LlmUsage;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Calls OpenRouter's {@code POST /chat/completions} with the fixed model from ENV (clients cannot choose the model).
 * Every call checks the quota first and records {@code llm_usage} afterwards (including on failure).
 */
@Component
public class OpenRouterChatClient {

    public record ChatCall(LlmUsage.Task task, UUID userId, UUID assignmentId, List<Map<String, Object>> messages,
                           int maxTokens) {
    }

    public record ChatResult(String content, Integer inputTokens, Integer outputTokens, long latencyMs) {
    }

    private final LlmProperties properties;
    private final OpenAiCompatibleHttp http;
    private final LlmUsageRecorder usage;

    public OpenRouterChatClient(LlmProperties properties, OpenAiCompatibleHttp http, LlmUsageRecorder usage) {
        this.properties = properties;
        this.http = http;
        this.usage = usage;
    }

    public boolean isConfigured() {
        return properties.isConfigured();
    }

    public String model() {
        return properties.model();
    }

    public ChatResult chat(ChatCall call) {
        if (!properties.isConfigured()) {
            throw new LlmException(LlmException.Kind.NOT_CONFIGURED, null);
        }
        usage.checkGenerationQuota(call.userId());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", properties.model());
        body.put("messages", call.messages());
        body.put("max_tokens", call.maxTokens() > 0 ? call.maxTokens() : properties.maxOutputTokens());
        body.put("temperature", 0.1);
        body.put("provider", Map.of("data_collection", properties.providerDataCollection()));
        body.put("usage", Map.of("include", true));

        long started = System.nanoTime();
        try {
            JsonNode json = http.postJson(properties.baseUrl(), properties.apiKey(), "/chat/completions", body,
                    Duration.ofSeconds(properties.requestTimeoutSeconds()));
            long latency = (System.nanoTime() - started) / 1_000_000;
            JsonNode content = json.path("choices").path(0).path("message").path("content");
            JsonNode u = json.path("usage");
            Integer in = u.hasNonNull("prompt_tokens") ? u.get("prompt_tokens").asInt() : null;
            Integer out = u.hasNonNull("completion_tokens") ? u.get("completion_tokens").asInt() : null;
            BigDecimal cost = u.hasNonNull("cost") ? u.get("cost").decimalValue() : null;
            if (!content.isTextual() || content.asText().isBlank()) {
                usage.record(call.userId(), call.assignmentId(), call.task(), properties.model(), "BAD_RESPONSE",
                        in, out, latency, cost);
                throw new LlmException(LlmException.Kind.BAD_RESPONSE, "empty content");
            }
            usage.record(call.userId(), call.assignmentId(), call.task(), properties.model(), "OK", in, out, latency, cost);
            return new ChatResult(content.asText(), in, out, latency);
        } catch (LlmException e) {
            if (e.getKind() != LlmException.Kind.BAD_RESPONSE) {
                usage.record(call.userId(), call.assignmentId(), call.task(), properties.model(), e.getKind().name(),
                        null, null, (System.nanoTime() - started) / 1_000_000, null);
            }
            throw e;
        }
    }
}
