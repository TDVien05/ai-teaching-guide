package com.aistudyguide.services.llm;

import com.aistudyguide.entity.llm.LlmUsage;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Calls OpenRouter's {@code POST /chat/completions} with the fixed model from ENV (clients cannot choose the model).
 * Every call checks the quota first and records {@code llm_usage} afterwards (including on failure).
 */
@Component
public class OpenRouterChatClient {

    private static final Logger log = LoggerFactory.getLogger(OpenRouterChatClient.class);

    /**
     * @param timeout           null uses the configured request timeout
     * @param disableReasoning  asks the model not to spend output tokens on reasoning
     * @param requireComplete   treats a reply cut off at the token limit as a bad response
     * @param countsTowardQuota whether the daily per-student quota is checked
     */
    public record Options(Duration timeout, boolean disableReasoning, boolean requireComplete,
                          boolean countsTowardQuota) {
        public static final Options DEFAULT = new Options(null, false, false, true);

        /**
         * Replies to students: a model that reasons first can spend every output token on it and never reach the
         * answer.
         */
        public static final Options TUTOR_CHAT = new Options(null, true, false, true);

        /**
         * A roadmap is one long JSON reply: a model that reasons first spends the output tokens on it, and the JSON
         * is cut off and rejected.
         */
        public static final Options ROADMAP = new Options(null, true, false, true);

        /** Admin document processing: long replies, no student quota (it is limited by pages per document). */
        public static Options longDocumentTask(Duration timeout) {
            return new Options(timeout, true, true, false);
        }
    }

    public record ChatCall(LlmUsage.Task task, UUID userId, UUID assignmentId, List<Map<String, Object>> messages,
                           int maxTokens, Options options) {
        public ChatCall(LlmUsage.Task task, UUID userId, UUID assignmentId, List<Map<String, Object>> messages,
                        int maxTokens) {
            this(task, userId, assignmentId, messages, maxTokens, Options.DEFAULT);
        }
    }

    public record ChatResult(String content, Integer inputTokens, Integer outputTokens, long latencyMs,
                             BigDecimal cost) {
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

    /** How big a request is, for logs: the content itself is never logged. */
    private record PromptSize(int textChars, int images) {
        static PromptSize of(List<Map<String, Object>> messages) {
            int chars = 0;
            int images = 0;
            for (Map<String, Object> message : messages) {
                Object content = message.get("content");
                if (content instanceof String text) {
                    chars += text.length();
                } else if (content instanceof List<?> parts) {
                    for (Object part : parts) {
                        if (part instanceof Map<?, ?> map && "image_url".equals(map.get("type"))) {
                            images++;
                        } else if (part instanceof Map<?, ?> map && map.get("text") instanceof String text) {
                            chars += text.length();
                        }
                    }
                }
            }
            return new PromptSize(chars, images);
        }
    }

    /** The provider's value, only if it looks like one of its short codes: provider text must not reach the log. */
    private static String finishReason(JsonNode json) {
        String reason = json.path("choices").path(0).path("finish_reason").asText("");
        return reason.matches("[a-z_]{1,30}") ? reason : "unknown";
    }

    public ChatResult chat(ChatCall call) {
        if (!properties.isConfigured()) {
            throw new LlmException(LlmException.Kind.NOT_CONFIGURED, null);
        }
        if (call.options().countsTowardQuota()) {
            usage.checkGenerationQuota(call.userId());
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", properties.model());
        body.put("messages", call.messages());
        body.put("max_tokens", call.maxTokens() > 0 ? call.maxTokens() : properties.maxOutputTokens());
        body.put("temperature", 0.1);
        body.put("provider", Map.of("data_collection", properties.providerDataCollection()));
        body.put("usage", Map.of("include", true));
        if (call.options().disableReasoning()) {
            body.put("reasoning", Map.of("enabled", false));
        }

        PromptSize size = PromptSize.of(call.messages());
        log.info("AI chat call: task={} model={} messages={} textChars={} images={} maxTokens={}",
                call.task(), properties.model(), call.messages().size(), size.textChars(),
                size.images(), body.get("max_tokens"));

        long started = System.nanoTime();
        try {
            JsonNode json = http.postJson(properties.baseUrl(), properties.apiKey(), "/chat/completions", body,
                    call.options().timeout() != null ? call.options().timeout()
                            : Duration.ofSeconds(properties.requestTimeoutSeconds()));
            long latency = (System.nanoTime() - started) / 1_000_000;
            JsonNode content = json.path("choices").path(0).path("message").path("content");
            JsonNode u = json.path("usage");
            Integer in = u.hasNonNull("prompt_tokens") ? u.get("prompt_tokens").asInt() : null;
            Integer out = u.hasNonNull("completion_tokens") ? u.get("completion_tokens").asInt() : null;
            BigDecimal cost = u.hasNonNull("cost") ? u.get("cost").decimalValue() : null;
            boolean truncated = call.options().requireComplete()
                    && "length".equals(json.path("choices").path(0).path("finish_reason").asText());
            log.info("AI chat result: task={} durationMs={} inputTokens={} outputTokens={} cost={} finishReason={} "
                            + "replyChars={}", call.task(), latency, in, out, cost,
                    finishReason(json), content.isTextual() ? content.asText().length() : 0);
            if (truncated || !content.isTextual() || content.asText().isBlank()) {
                log.warn("AI chat reply unusable: task={} reason={}", call.task(), truncated ? "truncated" : "empty");
                usage.record(call.userId(), call.assignmentId(), call.task(), properties.model(), "BAD_RESPONSE",
                        in, out, latency, cost);
                throw new LlmException(LlmException.Kind.BAD_RESPONSE, truncated ? "truncated" : "empty content");
            }
            usage.record(call.userId(), call.assignmentId(), call.task(), properties.model(), "OK", in, out, latency, cost);
            return new ChatResult(content.asText(), in, out, latency, cost);
        } catch (LlmException e) {
            log.warn("AI chat call failed: task={} kind={} durationMs={}", call.task(), e.getKind(),
                    (System.nanoTime() - started) / 1_000_000);
            if (e.getKind() != LlmException.Kind.BAD_RESPONSE) {
                usage.record(call.userId(), call.assignmentId(), call.task(), properties.model(), e.getKind().name(),
                        null, null, (System.nanoTime() - started) / 1_000_000, null);
            }
            throw e;
        }
    }
}
