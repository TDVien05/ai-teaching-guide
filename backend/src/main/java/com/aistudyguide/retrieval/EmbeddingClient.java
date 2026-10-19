package com.aistudyguide.retrieval;

import com.aistudyguide.llm.LlmException;
import com.aistudyguide.llm.LlmProperties;
import com.aistudyguide.llm.LlmUsage;
import com.aistudyguide.llm.LlmUsageRecorder;
import com.aistudyguide.llm.OpenAiCompatibleHttp;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Gọi {@code POST /embeddings} (OpenAI-compatible; mặc định OpenRouter). Ghi {@code llm_usage} task EMBEDDING. */
@Component
public class EmbeddingClient {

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

    /** @param userId người dùng phát sinh request (tìm kiếm), hoặc {@code null} cho job ingest nền */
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
            return new EmbeddingBatch(List.of(vectors), dims);
        } catch (LlmException e) {
            usage.record(userId, null, LlmUsage.Task.EMBEDDING, properties.model(), e.getKind().name(), null, null,
                    (System.nanoTime() - started) / 1_000_000, (BigDecimal) null);
            throw e;
        }
    }
}
