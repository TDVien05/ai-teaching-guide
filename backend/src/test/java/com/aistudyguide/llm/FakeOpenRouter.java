package com.aistudyguide.llm;

import com.aistudyguide.common.TextFolding;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * OpenRouter giả chạy trên HTTP thật (chỉ dùng trong automated test, không bao giờ dùng trong app).
 * - {@code /models}: model vision có input "image"
 * - {@code /chat/completions}: trả JSON chép đề hoặc mô tả hình tuỳ prompt
 * - {@code /embeddings}: vector bag-of-words có hash (64 chiều) để tìm kiếm ngữ nghĩa có tính quyết định
 */
public final class FakeOpenRouter implements AutoCloseable {

    public static final String API_KEY = "test-key-not-real";
    public static final String VISION_MODEL = "test/vision-model";
    public static final String EMBEDDING_MODEL = "test/embedding-model";
    public static final int DIMENSIONS = 64;
    public static final String TRANSCRIBED = "Bai 1: Tinh dien tich tam giac ABC biet day BC = 6 cm va chieu cao AH = 4 cm.";
    public static final String FIGURE = "Tam giac ABC vuong tai A, canh AB ghi 3 cm, canh AC ghi 4 cm.";

    public record Recorded(String path, String authorization, JsonNode body) {
    }

    private final HttpServer server;
    private final ObjectMapper json = new ObjectMapper();
    private final List<Recorded> requests = Collections.synchronizedList(new ArrayList<>());
    private volatile boolean visionSupported = true;

    public FakeOpenRouter() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/models", this::models);
        server.createContext("/api/v1/chat/completions", this::chat);
        server.createContext("/api/v1/embeddings", this::embeddings);
        server.start();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/api/v1";
    }

    public List<Recorded> requests() {
        synchronized (requests) {
            return List.copyOf(requests);
        }
    }

    public void setVisionSupported(boolean supported) {
        this.visionSupported = supported;
    }

    private void models(HttpExchange ex) throws IOException {
        record(ex, null);
        write(ex, 200, Map.of("data", List.of(Map.of("id", VISION_MODEL,
                "architecture", Map.of("input_modalities", visionSupported ? List.of("text", "image") : List.of("text"))))));
    }

    private void chat(HttpExchange ex) throws IOException {
        JsonNode body = json.readTree(ex.getRequestBody());
        record(ex, body);
        String system = body.path("messages").path(0).path("content").asText();
        Map<String, Object> content = system.contains("MÔ TẢ HÌNH")
                ? Map.of("readable", true, "text", "", "figures", List.of(FIGURE), "warnings", List.of())
                : Map.of("readable", true, "text", TRANSCRIBED, "figures", List.of(), "warnings", List.of());
        write(ex, 200, Map.of(
                "choices", List.of(Map.of("message", Map.of("role", "assistant",
                        "content", "```json\n" + json.writeValueAsString(content) + "\n```"))),
                "usage", Map.of("prompt_tokens", 900, "completion_tokens", 120, "cost", 0.00042)));
    }

    private void embeddings(HttpExchange ex) throws IOException {
        JsonNode body = json.readTree(ex.getRequestBody());
        record(ex, body);
        List<Map<String, Object>> data = new ArrayList<>();
        int i = 0;
        for (JsonNode input : body.path("input")) {
            data.add(Map.of("object", "embedding", "index", i++, "embedding", vector(input.asText())));
        }
        write(ex, 200, Map.of("object", "list", "model", EMBEDDING_MODEL, "data", data,
                "usage", Map.of("prompt_tokens", 10 * data.size(), "total_tokens", 10 * data.size(), "cost", 0.000001)));
    }

    /** Bag-of-words có hash, chuẩn hoá L2: văn bản có nhiều từ chung -> cosine cao. */
    public static double[] vector(String text) {
        double[] v = new double[DIMENSIONS];
        for (String token : TextFolding.fold(text).split("[^\\p{L}\\p{N}]+")) {
            if (token.length() > 1) {
                v[Math.floorMod(token.hashCode(), DIMENSIONS)] += 1.0;
            }
        }
        double norm = 0;
        for (double x : v) {
            norm += x * x;
        }
        norm = Math.sqrt(norm);
        if (norm == 0) {
            v[0] = 1;
            return v;
        }
        for (int k = 0; k < v.length; k++) {
            v[k] /= norm;
        }
        return v;
    }

    private void record(HttpExchange ex, JsonNode body) {
        requests.add(new Recorded(ex.getRequestURI().getPath(), ex.getRequestHeaders().getFirst("Authorization"), body));
    }

    private void write(HttpExchange ex, int status, Object payload) throws IOException {
        byte[] bytes = json.writeValueAsString(payload).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
