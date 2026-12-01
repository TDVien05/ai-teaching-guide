package com.aistudyguide.services.retrieval;

import com.aistudyguide.entity.llm.LlmUsage;
import com.aistudyguide.services.llm.LlmException;
import com.aistudyguide.services.llm.LlmProperties;
import com.aistudyguide.services.llm.LlmUsageRecorder;
import com.aistudyguide.services.llm.OpenAiCompatibleHttp;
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

/** Calls {@code POST /embeddings} (OpenAI-compatible; OpenRouter by default). Records {@code llm_usage} with task EMBEDDING. */
@Component
public class EmbeddingClient {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingClient.class);

    public record EmbeddingBatch(List<float[]> vectors, int dimensions) {
    }

    private final EmbeddingProperties properties;
    private final LlmProperties llm;
    private final OpenAiCompatibleHttp http;
    private final LlmUsageRecorder usage;

    public EmbeddingClient(EmbeddingProperties properties, LlmProperties llm, OpenAiCompatibleHttp http,
                           LlmUsageRecorder usage) {
        this.properties = properties;
        this.llm = llm;
        this.http = http;
        this.usage = usage;
    }

    public boolean isConfigured() {
        return properties.isConfigured(llm);
    }

    public String model() {
        return properties.model();
    }

    /** @param userId the user who triggered the request (search), or {@code null} for background ingest jobs */
    public EmbeddingBatch embed(List<String> inputs, UUID userId) {
        if (!isConfigured()) {
            throw new LlmException(LlmException.Kind.NOT_CONFIGURED, null);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", properties.model());
        body.put("input", inputs);
        body.put("encoding_format", "float");
        if (properties.dimensions() > 0) {
            body.put("dimensions", properties.dimensions());
        }
        body.put("provider", Map.of("data_collection", llm.providerDataCollection()));

        log.info("AI embedding call: model={} inputs={} textChars={}", properties.model(), inputs.size(),
                inputs.stream().mapToInt(String::length).sum());
        long started = System.nanoTime();
        try {
            JsonNode json = http.postJson(properties.effectiveBaseUrl(llm), properties.effectiveApiKey(llm),
                    "/embeddings", body, Duration.ofSeconds(llm.requestTimeoutSeconds()));
            float[][] vectors = new float[inputs.size()][];
            int position = 0;
            for (JsonNode item : json.path("data")) {
                int index = item.has("index") ? item.get("index").asInt() : position;
                position++;
                JsonNode embedding = item.path("embedding");
                if (index < 0 || index >= vectors.length || !embedding.isArray() || embedding.isEmpty()) {
                    throw new LlmException(LlmException.Kind.BAD_RESPONSE, "invalid embedding item");
                }
                float[] v = new float[embedding.size()];
                for (int i = 0; i < v.length; i++) {
                    v[i] = (float) embedding.get(i).asDouble();
                }
                vectors[index] = v;
            }
            int dims = -1;
            for (float[] v : vectors) {
                if (v == null || (dims != -1 && v.length != dims)) {
                    throw new LlmException(LlmException.Kind.BAD_RESPONSE, "missing or inconsistent embeddings");
                }
                dims = v.length;
            }
            JsonNode u = json.path("usage");
            usage.record(userId, null, LlmUsage.Task.EMBEDDING, properties.model(), "OK",
                    u.hasNonNull("prompt_tokens") ? u.get("prompt_tokens").asInt() : null, 0,
                    (System.nanoTime() - started) / 1_000_000,
                    u.hasNonNull("cost") ? u.get("cost").decimalValue() : null);
            log.info("AI embedding result: vectors={} dimensions={} durationMs={} inputTokens={} cost={}",
                    vectors.length, dims, (System.nanoTime() - started) / 1_000_000,
                    u.path("prompt_tokens").asInt(0), u.path("cost").asDouble(0));
            return new EmbeddingBatch(List.of(vectors), dims);
        } catch (LlmException e) {
            log.warn("AI embedding call failed: kind={} durationMs={}", e.getKind(),
                    (System.nanoTime() - started) / 1_000_000);
            usage.record(userId, null, LlmUsage.Task.EMBEDDING, properties.model(), e.getKind().name(), null, null,
                    (System.nanoTime() - started) / 1_000_000, (BigDecimal) null);
            throw e;
        }
    }
}
