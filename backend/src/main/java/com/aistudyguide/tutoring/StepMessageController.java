package com.aistudyguide.tutoring;

import com.aistudyguide.common.ApiException;
import com.aistudyguide.common.PageResponse;
import com.aistudyguide.llm.LlmAvailability;
import com.aistudyguide.roadmap.RoadmapStepRepository;
import com.aistudyguide.security.AppUserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Chat theo bước. Phase 1: đọc lịch sử + kiểm tra đầu vào; tạo phản hồi AI (GUIDE_STEP) ở Phase 3.
 */
@RestController
@RequestMapping("/api/v1/steps")
public class StepMessageController {

    public record SendMessageRequest(
            @NotBlank(message = "Em hãy nhập nội dung tin nhắn.")
            @Size(max = 2000, message = "Tin nhắn tối đa 2000 ký tự.")
            String message,
            boolean requestHint) {
    }

    public record MessageView(UUID id, Message.Sender sender, String body, Message.FeedbackType feedbackType,
                              Integer hintLevel, Instant createdAt) {
        static MessageView from(Message m) {
            return new MessageView(m.getId(), m.getSender(), m.getBody(), m.getFeedbackType(), m.getHintLevel(),
                    m.getCreatedAt());
        }
    }

    private final RoadmapStepRepository steps;
    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final LlmAvailability llm;

    public StepMessageController(RoadmapStepRepository steps, ConversationRepository conversations,
                                 MessageRepository messages, LlmAvailability llm) {
        this.steps = steps;
        this.conversations = conversations;
        this.messages = messages;
        this.llm = llm;
    }

    @GetMapping("/{stepId}/messages")
    @Transactional(readOnly = true)
    public PageResponse<MessageView> history(@AuthenticationPrincipal AppUserPrincipal principal,
                                             @PathVariable UUID stepId,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "50") int size) {
        steps.findOwned(stepId, principal.getId()).orElseThrow(ApiException::notFound);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), PageResponse.clampSize(size));
        return conversations.findByStepId(stepId)
                .map(c -> PageResponse.from(messages.findByConversationIdOrderByCreatedAtAsc(c.getId(), pageable),
                        MessageView::from))
                .orElseGet(() -> new PageResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0));
    }

    @PostMapping("/{stepId}/messages")
    public MessageView send(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID stepId,
                            @Valid @RequestBody SendMessageRequest request) {
        steps.findOwned(stepId, principal.getId()).orElseThrow(ApiException::notFound);
        throw llm.unavailable();
    }
}
