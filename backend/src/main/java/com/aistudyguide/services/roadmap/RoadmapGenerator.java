package com.aistudyguide.services.roadmap;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.entity.assignment.Assignment;
import com.aistudyguide.entity.llm.LlmUsage;
import com.aistudyguide.services.assignment.Subjects;
import com.aistudyguide.services.llm.LlmException;
import com.aistudyguide.services.llm.OpenRouterChatClient;
import com.aistudyguide.services.llm.PromptTemplates;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class RoadmapGenerator {

    private static final Logger log = LoggerFactory.getLogger(RoadmapGenerator.class);
    /** The prompt asks for at most 300 characters per step field; the extra room avoids rejecting near misses. */
    static final int MAX_STEP_TEXT_CHARS = 400;
    private static final Pattern ANSWER_LEAK = Pattern.compile(
            "đáp án là|kết quả là|chọn đáp án|(?:đoạn|bài) văn mẫu\\s*:|(?:mở bài|thân bài|kết bài)\\s*:[^\\n]{200,}");
    private static final String INVALID_MESSAGE = "Trợ giảng chưa tạo được lộ trình phù hợp. Em thử lại sau nhé.";

    private final OpenRouterChatClient client;
    private final PromptTemplates prompts;
    private final ObjectMapper mapper;

    public RoadmapGenerator(OpenRouterChatClient client, PromptTemplates prompts, ObjectMapper mapper) {
        this.client = client;
        this.prompts = prompts;
        this.mapper = mapper;
    }

    /** A full roadmap in Vietnamese ran past 2400 tokens and was cut off mid-JSON. */
    private static final int MAX_OUTPUT_TOKENS = 4000;

    public RoadmapDraft generate(UUID userId, Assignment assignment) {
        String input;
        try {
            input = mapper.writeValueAsString(Map.of(
                    "grade", assignment.getGrade(),
                    "subject", assignment.getSubject() == null ? Subjects.LITERATURE : assignment.getSubject(),
                    "title", assignment.getTitle(),
                    "confirmedAssignmentText", assignment.getConfirmedPromptText()));
        } catch (JsonProcessingException e) {
            throw invalid();
        }

        var system = prompts.get("roadmap");
        List<Map<String, Object>> messages = List.of(
                Map.of("role", "system", "content", system.text()),
                Map.of("role", "user", "content", input));
        String completion;
        try {
            completion = client.chat(new OpenRouterChatClient.ChatCall(LlmUsage.Task.ROADMAP, userId,
                    assignment.getId(), messages, MAX_OUTPUT_TOKENS, OpenRouterChatClient.Options.ROADMAP)).content();
        } catch (LlmException e) {
            throw mapLlmError(e);
        }

        RoadmapDraft draft = parse(completion, assignment);
        if (draft != null && draft.needsClarification()) {
            throw clarification(draft);
        }
        if (draft == null) {
            log.warn("Roadmap reply rejected, asking once more");
            messages = List.of(
                    Map.of("role", "system", "content", system.text()),
                    Map.of("role", "user", "content", input),
                    Map.of("role", "assistant", "content", completion),
                    Map.of("role", "user", "content", "Phản hồi trước không đúng schema hoặc chính sách. Hãy tạo lại đúng một JSON hợp lệ theo yêu cầu hệ thống, không thêm markdown."));
            try {
                completion = client.chat(new OpenRouterChatClient.ChatCall(LlmUsage.Task.ROADMAP, userId,
                        assignment.getId(), messages, MAX_OUTPUT_TOKENS, OpenRouterChatClient.Options.ROADMAP)).content();
            } catch (LlmException e) {
                throw mapLlmError(e);
            }
            draft = parse(completion, assignment);
        }
        if (draft == null) {
            log.warn("Roadmap generation failed: code=ROADMAP_INVALID_RESPONSE");
            throw invalid();
        }
        log.info("Roadmap draft accepted: steps={} needsClarification={}", draft.steps().size(),
                draft.needsClarification());
        return draft;
    }

    private RoadmapDraft parse(String content, Assignment assignment) {
        try {
            int start = content.indexOf('{');
            int end = content.lastIndexOf('}');
            if (start < 0 || end < start) return rejected("no_json");
            RoadmapDraft draft = mapper.readValue(content.substring(start, end + 1), RoadmapDraft.class);
            if (!"1.0".equals(draft.schemaVersion()) || !"vi-VN".equals(draft.language())
                    || draft.grade() != assignment.getGrade()) return rejected("schema_language_or_grade");
            if (draft.needsClarification()) {
                return blankOrLong(draft.clarificationQuestion(), 500)
                        || draft.steps() == null || !draft.steps().isEmpty() ? rejected("bad_clarification") : draft;
            }
            if (blankOrLong(draft.topic(), 200) || blankOrLong(draft.learningGoal(), 500)
                    || draft.steps() == null || draft.steps().size() < 3 || draft.steps().size() > 8) {
                return rejected("topic_goal_or_step_count");
            }
            for (int i = 0; i < draft.steps().size(); i++) {
                RoadmapDraft.Step step = draft.steps().get(i);
                if (step == null || step.order() != i + 1 || blankOrLong(step.title(), 150)
                        || blankOrLong(step.objective(), 500) || blankOrLong(step.studentAction(), 1000)
                        || blankOrLong(step.guidingQuestion(), 500) || blankOrLong(step.selfCheck(), 500)
                        || Stream.of(step.title(), step.objective(), step.studentAction(), step.guidingQuestion(),
                                step.selfCheck()).anyMatch(RoadmapGenerator::leaksAnswer)) {
                    return rejected("step_fields_or_leak_check step=" + (i + 1));
                }
            }
            return draft;
        } catch (Exception e) {
            return rejected("unreadable_json " + e.getClass().getSimpleName());
        }
    }

    /** @param reason a fixed code, never text from the reply */
    private static RoadmapDraft rejected(String reason) {
        log.warn("Roadmap reply failed validation: reason={}", reason);
        return null;
    }

    private static boolean blankOrLong(String value, int max) {
        return value == null || value.isBlank() || value.length() > max;
    }

    /**
     * Heuristic for Literature: the main leak is text a student could copy, i.e. a sample essay or paragraph.
     * Short outline instructions such as "Mở bài: nêu vấn đề" are allowed.
     */
    static boolean leaksAnswer(String value) {
        String text = value.toLowerCase(java.util.Locale.ROOT);
        return text.length() > MAX_STEP_TEXT_CHARS || ANSWER_LEAK.matcher(text).find();
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.BAD_GATEWAY, "ROADMAP_INVALID_RESPONSE", INVALID_MESSAGE);
    }

    private static ApiException clarification(RoadmapDraft draft) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "ROADMAP_NEEDS_CLARIFICATION",
                draft.clarificationQuestion());
    }

    private static ApiException mapLlmError(LlmException error) {
        log.warn("Roadmap generation failed: aiError={}", error.getKind());
        return switch (error.getKind()) {
            case NOT_CONFIGURED -> new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "LLM_NOT_CONFIGURED",
                    "Tính năng AI chưa được cấu hình. Em hãy nhờ người quản trị thiết lập nhé.");
            case QUOTA_EXCEEDED -> new ApiException(HttpStatus.TOO_MANY_REQUESTS, "QUOTA_EXCEEDED",
                    "Em đã dùng hết lượt tạo lộ trình hôm nay. Hãy thử lại sau nhé.");
            default -> new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_UNAVAILABLE",
                    "Trợ giảng đang gặp sự cố. Em hãy thử lại sau ít phút nhé.");
        };
    }
}
