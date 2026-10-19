package com.aistudyguide.roadmap;

import com.aistudyguide.assignment.Assignment;
import com.aistudyguide.common.ApiException;
import com.aistudyguide.llm.LlmException;
import com.aistudyguide.llm.LlmUsage;
import com.aistudyguide.llm.OpenRouterChatClient;
import com.aistudyguide.llm.PromptTemplates;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class RoadmapGenerator {
    private static final String INVALID_MESSAGE = "Trợ giảng chưa tạo được lộ trình phù hợp. Em thử lại sau nhé.";

    private final OpenRouterChatClient client;
    private final PromptTemplates prompts;
    private final ObjectMapper mapper;

    public RoadmapGenerator(OpenRouterChatClient client, PromptTemplates prompts, ObjectMapper mapper) {
        this.client = client;
        this.prompts = prompts;
        this.mapper = mapper;
    }

    public RoadmapDraft generate(UUID userId, Assignment assignment) {
        String input;
        try {
            input = mapper.writeValueAsString(Map.of(
                    "grade", assignment.getGrade(),
                    "subject", assignment.getSubject() == null ? "Chưa xác định" : assignment.getSubject(),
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
                    assignment.getId(), messages, 2400)).content();
        } catch (LlmException e) {
            throw mapLlmError(e);
        }

        RoadmapDraft draft = parse(completion, assignment);
        if (draft != null && draft.needsClarification()) {
            throw clarification(draft);
        }
        if (draft == null) {
            messages = List.of(
                    Map.of("role", "system", "content", system.text()),
                    Map.of("role", "user", "content", input),
                    Map.of("role", "assistant", "content", completion),
                    Map.of("role", "user", "content", "Phản hồi trước không đúng schema hoặc chính sách. Hãy tạo lại đúng một JSON hợp lệ theo yêu cầu hệ thống, không thêm markdown."));
            try {
                completion = client.chat(new OpenRouterChatClient.ChatCall(LlmUsage.Task.ROADMAP, userId,
                        assignment.getId(), messages, 2400)).content();
            } catch (LlmException e) {
                throw mapLlmError(e);
            }
            draft = parse(completion, assignment);
        }
        if (draft == null) throw invalid();
        return draft;
    }

    private RoadmapDraft parse(String content, Assignment assignment) {
        try {
            int start = content.indexOf('{');
            int end = content.lastIndexOf('}');
            if (start < 0 || end < start) return null;
            RoadmapDraft draft = mapper.readValue(content.substring(start, end + 1), RoadmapDraft.class);
            if (!"1.0".equals(draft.schemaVersion()) || !"vi-VN".equals(draft.language())
                    || draft.grade() != assignment.getGrade()) return null;
            if (draft.needsClarification()) {
                return blankOrLong(draft.clarificationQuestion(), 500)
                        || draft.steps() == null || !draft.steps().isEmpty() ? null : draft;
            }
            if (blankOrLong(draft.topic(), 200) || blankOrLong(draft.learningGoal(), 500)
                    || draft.steps() == null || draft.steps().size() < 3 || draft.steps().size() > 8) return null;
            for (int i = 0; i < draft.steps().size(); i++) {
                RoadmapDraft.Step step = draft.steps().get(i);
                if (step == null || step.order() != i + 1 || blankOrLong(step.title(), 150)
                        || blankOrLong(step.objective(), 500) || blankOrLong(step.studentAction(), 1000)
                        || blankOrLong(step.guidingQuestion(), 500) || blankOrLong(step.selfCheck(), 500)
                        || leaksAnswer(step.studentAction()) || leaksAnswer(step.selfCheck())) return null;
            }
            return draft;
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean blankOrLong(String value, int max) {
        return value == null || value.isBlank() || value.length() > max;
    }

    private static boolean leaksAnswer(String value) {
        String text = value.toLowerCase(java.util.Locale.ROOT);
        return text.contains("đáp án là") || text.contains("kết quả là") || text.contains("vậy x =")
                || text.contains("chọn đáp án") || text.contains("bài văn hoàn chỉnh");
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.BAD_GATEWAY, "ROADMAP_INVALID_RESPONSE", INVALID_MESSAGE);
    }

    private static ApiException clarification(RoadmapDraft draft) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "ROADMAP_NEEDS_CLARIFICATION",
                draft.clarificationQuestion());
    }

    private static ApiException mapLlmError(LlmException error) {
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
