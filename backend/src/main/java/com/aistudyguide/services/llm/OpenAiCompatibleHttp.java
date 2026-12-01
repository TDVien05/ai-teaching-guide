package com.aistudyguide.services.llm;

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
 * JSON over HTTP to an OpenAI-compatible API (OpenRouter). Limited retries with backoff ONLY for transient errors
 * (429/5xx/408); no retry on timeout, to stay within the time budget (PROJECT.md §8).
 * Request and response bodies are not logged.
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

    /** For tests: shortens the wait between retries. */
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
            long started = System.nanoTime();
            log.info("AI HTTP request: method={} path={} attempt={}/{} timeoutMs={}", body == null ? "GET" : "POST",
                    path, attempt + 1, MAX_RETRIES + 1, timeout.toMillis());
            try {
                return call(client, path, body, started);
            } catch (LlmException e) {
                last = e;
                boolean retry = e.getKind() != LlmException.Kind.TIMEOUT && e.isTransient() && attempt < MAX_RETRIES;
                // The exception message only holds safe technical detail (HTTP status), see LlmException.
                log.warn("AI HTTP failed: path={} attempt={} durationMs={} willRetry={} error=\"{}\"", path,
                        attempt + 1, millisSince(started), retry, e.getMessage());
                if (e.getKind() == LlmException.Kind.TIMEOUT || !e.isTransient()) {
                    throw e;
                }
            }
        }
        throw last;
    }

    private JsonNode call(RestClient client, String path, Object body, long started) {
        try {
            RestClient.RequestHeadersSpec<?> spec = body == null
                    ? client.get().uri(path)
                    : client.post().uri(path).contentType(MediaType.APPLICATION_JSON).body(body);
            return spec.exchange((request, response) -> {
                HttpStatusCode status = response.getStatusCode();
                byte[] bytes = response.getBody().readAllBytes();
                log.info("AI HTTP response: path={} status={} durationMs={} responseBytes={}", path, status.value(),
                        millisSince(started), bytes.length);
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

    private static long millisSince(long startedNanos) {
        return (System.nanoTime() - startedNanos) / 1_000_000;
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
        // a 408 from the provider can still be retried (unlike a read timeout on our side)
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
