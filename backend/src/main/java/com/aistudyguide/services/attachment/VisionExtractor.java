package com.aistudyguide.services.attachment;

import com.aistudyguide.common.lib.TextNormalizer;
import com.aistudyguide.entity.llm.LlmUsage;
import com.aistudyguide.services.llm.LlmException;
import com.aistudyguide.services.llm.OpenRouterChatClient;
import com.aistudyguide.services.llm.PromptTemplates;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Reads images with EXACTLY the configured OpenRouter model (no second model). Only page images are sent, never the
 * student's name, email or grade. Output is parsed and validated; the raw completion is never returned.
 */
@Component
public class VisionExtractor {

    private static final Logger log = LoggerFactory.getLogger(VisionExtractor.class);

    public enum Mode { TRANSCRIBE, DESCRIBE_FIGURES }

    public record VisionResult(boolean readable, String text, List<String> figures, List<String> warnings) {
    }

    static final int MAX_TEXT_CHARS = 20_000;
    static final int MAX_FIGURES = 12;
    static final int MAX_FIGURE_CHARS = 1_500;
    static final int MAX_WARNINGS = 5;
    static final int MAX_WARNING_CHARS = 200;

    private final OpenRouterChatClient chat;
    private final PromptTemplates prompts;
    private final ObjectMapper objectMapper;

    public VisionExtractor(OpenRouterChatClient chat, PromptTemplates prompts, ObjectMapper objectMapper) {
        this.chat = chat;
        this.prompts = prompts;
        this.objectMapper = objectMapper;
    }

    public VisionResult extract(Mode mode, UUID userId, UUID assignmentId, byte[] image, String mediaType) {
        PromptTemplates.Prompt prompt = prompts.get(mode == Mode.TRANSCRIBE ? "extract-page" : "describe-figures");
        String dataUrl = "data:" + mediaType + ";base64," + Base64.getEncoder().encodeToString(image);
        List<Map<String, Object>> messages = List.of(
                Map.of("role", "system", "content", prompt.text()),
                Map.of("role", "user", "content", List.of(
                        Map.of("type", "text", "text", mode == Mode.TRANSCRIBE
                                ? "Đây là ảnh một trang đề bài. Hãy làm đúng yêu cầu và trả về JSON."
                                : "Đây là ảnh một trang đề bài có hình. Hãy mô tả các hình và trả về JSON."),
                        Map.of("type", "image_url", "image_url", Map.of("url", dataUrl)))));
        log.info("Vision call: mode={} imageBytes={} promptVersion={}", mode, image.length, prompt.version());
        OpenRouterChatClient.ChatResult result = chat.chat(new OpenRouterChatClient.ChatCall(
                LlmUsage.Task.EXTRACTION, userId, assignmentId, messages, mode == Mode.TRANSCRIBE ? 3000 : 1200));
        VisionResult parsed = parse(result.content(), objectMapper);
        log.info("Vision result: mode={} readable={} textChars={} figures={}", mode, parsed.readable(),
                parsed.text().length(), parsed.figures().size());
        return parsed;
    }

    /** Strict JSON parsing: accepts code fences, truncates long values, drops fields of the wrong type. */
    static VisionResult parse(String content, ObjectMapper objectMapper) {
        String json = content.strip();
        int start = json.indexOf('{');
        int end = json.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new LlmException(LlmException.Kind.BAD_RESPONSE, "no json object");
        }
        JsonNode node;
        try {
            node = objectMapper.readTree(json.substring(start, end + 1));
        } catch (Exception e) {
            throw new LlmException(LlmException.Kind.BAD_RESPONSE, "invalid json");
        }
        if (!node.isObject()) {
            throw new LlmException(LlmException.Kind.BAD_RESPONSE, "not an object");
        }
        boolean readable = !node.has("readable") || node.get("readable").asBoolean(true);
        String text = node.path("text").isTextual() ? TextNormalizer.normalizeOrNull(node.get("text").asText()) : null;
        if (text != null && text.length() > MAX_TEXT_CHARS) {
            text = text.substring(0, MAX_TEXT_CHARS);
        }
        return new VisionResult(readable, text == null ? "" : text,
                strings(node.path("figures"), MAX_FIGURES, MAX_FIGURE_CHARS),
                strings(node.path("warnings"), MAX_WARNINGS, MAX_WARNING_CHARS));
    }

    private static List<String> strings(JsonNode array, int maxItems, int maxChars) {
        List<String> out = new ArrayList<>();
        if (!array.isArray()) {
            return out;
        }
        for (JsonNode item : array) {
            if (out.size() >= maxItems) {
                break;
            }
            String s = item.isTextual() ? TextNormalizer.normalizeOrNull(item.asText()) : null;
            if (s != null) {
                out.add(s.length() > maxChars ? s.substring(0, maxChars) : s);
            }
        }
        return out;
    }
}
