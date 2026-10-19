package com.aistudyguide.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * HTTP JSON tới API tương thích OpenAI (OpenRouter). Retry có giới hạn với backoff CHỈ cho lỗi tạm thời
 * (429/5xx/408), không retry khi timeout để không vượt ngân sách thời gian (PROJECT.md §8).
 * Không log request/response body.
 */
@Component
public class OpenAiCompatibleHttp {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleHttp.class);
    static final int MAX_RETRIES = 2;

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .version(HttpClient.Version.HTTP_1_1)
            .build();
    private volatile long backoffBaseMillis = 1000;

    public OpenAiCompatibleHttp(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** Cho test: giảm thời gian chờ giữa các lần retry. */
    void setBackoffBaseMillis(long millis) {
        this.backoffBaseMillis = millis;
    }

    public JsonNode postJson(String baseUrl, String apiKey, String path, Object body, Duration timeout) {
        return execute(baseUrl, apiKey, path, body, timeout);
    }

    public JsonNode getJson(String baseUrl, String apiKey, String path, Duration timeout) {
        return execute(baseUrl, apiKey, path, null, timeout);
    }

    private JsonNode execute(String baseUrl, String apiKey, String path, Object body, Duration timeout) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(timeout);
        RestClient client = RestClient.builder()
                .requestFactory(factory)
                .baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .defaultHeader("X-Title", "AI Study Guide")
                .build();

        LlmException last = null;
        for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
            if (attempt > 0) {
                sleep(backoffBaseMillis * (1L << (attempt - 1)));
            }
            try {
                return call(client, path, body);
            } catch (LlmException e) {
                last = e;
                if (e.getKind() == LlmException.Kind.TIMEOUT || !e.isTransient()) {
                    throw e;
                }
                log.warn("LLM transient error on {} (attempt {}): {}", path, attempt + 1, e.getKind());
            }
        }
        throw last;
    }

    private JsonNode call(RestClient client, String path, Object body) {
        try {
            RestClient.RequestHeadersSpec<?> spec = body == null
                    ? client.get().uri(path)
                    : client.post().uri(path).contentType(MediaType.APPLICATION_JSON).body(body);
            return spec.exchange((request, response) -> {
                HttpStatusCode status = response.getStatusCode();
                byte[] bytes = response.getBody().readAllBytes();
                if (status.is2xxSuccessful()) {
                    try {
                        return objectMapper.readTree(bytes);
                    } catch (IOException e) {
                        throw new LlmException(LlmException.Kind.BAD_RESPONSE, "invalid json");
                    }
                }
                throw mapStatus(status.value());
            });
        } catch (ResourceAccessException e) {
            if (hasCause(e, HttpTimeoutException.class) || hasCause(e, java.net.SocketTimeoutException.class)) {
                throw new LlmException(LlmException.Kind.TIMEOUT, "read timeout");
            }
            throw new LlmException(LlmException.Kind.PROVIDER_ERROR, "io: " + e.getClass().getSimpleName());
        }
    }

    static LlmException mapStatus(int status) {
        LlmException.Kind kind = switch (status) {
            case 401, 403 -> LlmException.Kind.AUTH_ERROR;
            case 402 -> LlmException.Kind.INSUFFICIENT_CREDITS;
            case 404 -> LlmException.Kind.MODEL_UNAVAILABLE;
            case 408 -> LlmException.Kind.TIMEOUT;
            case 429 -> LlmException.Kind.RATE_LIMITED;
            case 400, 413, 422 -> LlmException.Kind.BAD_REQUEST;
            default -> status >= 500 ? LlmException.Kind.PROVIDER_ERROR : LlmException.Kind.BAD_REQUEST;
        };
        // 408 từ provider vẫn retry được (khác với read timeout phía mình)
        if (status == 408) {
            return new LlmException(LlmException.Kind.PROVIDER_ERROR, "http 408");
        }
        return new LlmException(kind, "http " + status);
    }

    private static boolean hasCause(Throwable t, Class<? extends Throwable> type) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (type.isInstance(c)) {
                return true;
            }
        }
        return false;
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException(LlmException.Kind.PROVIDER_ERROR, "interrupted");
        }
    }
}
