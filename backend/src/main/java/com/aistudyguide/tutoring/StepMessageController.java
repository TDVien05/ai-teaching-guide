package com.aistudyguide.tutoring;

import com.aistudyguide.common.ApiException;
import com.aistudyguide.common.PageResponse;
import com.aistudyguide.assignment.Assignment;
import com.aistudyguide.assignment.AssignmentRepository;
import com.aistudyguide.common.JobEventHub;
import com.aistudyguide.roadmap.RoadmapRepository;
import com.aistudyguide.roadmap.RoadmapStepRepository;
import com.aistudyguide.security.AppUserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Chat theo bước bài tập.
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
    private final RoadmapRepository roadmaps;
    private final AssignmentRepository assignments;
    private final StepChatWorker worker;
    private final JobEventHub events;

    public StepMessageController(RoadmapStepRepository steps, ConversationRepository conversations,
                                 MessageRepository messages, RoadmapRepository roadmaps,
                                 AssignmentRepository assignments, StepChatWorker worker, JobEventHub events) {
        this.steps = steps;
        this.conversations = conversations;
        this.messages = messages;
        this.roadmaps = roadmaps;
        this.assignments = assignments;
        this.worker = worker;
        this.events = events;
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
    @Transactional
    public ResponseEntity<JobAccepted> send(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID stepId,
                            @Valid @RequestBody SendMessageRequest request) {
        UUID userId = principal.getId();
        var step = steps.findOwned(stepId, userId).orElseThrow(ApiException::notFound);
        var roadmap = roadmaps.findById(step.getRoadmapId()).orElseThrow(ApiException::notFound);
        Assignment assignment = assignments.findByIdAndUserId(roadmap.getAssignmentId(), userId)
                .orElseThrow(ApiException::notFound);
        var conversation = conversations.findByStepId(stepId)
                .orElseGet(() -> conversations.saveAndFlush(new Conversation(assignment.getId(), stepId)));
        Message studentMessage = messages.saveAndFlush(new Message(conversation.getId(), Message.Sender.STUDENT,
                request.message(), request.requestHint() ? Message.FeedbackType.HINT : Message.FeedbackType.QUESTION, null));
        UUID jobId = UUID.randomUUID();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                try {
                    events.publish(userId, "job", java.util.Map.of("type", "STEP_CHAT", "jobId", jobId,
                            "stepId", stepId, "status", "QUEUED"));
                    worker.queue(userId, stepId, conversation.getId(), studentMessage.getId(), request.message(),
                            request.requestHint(), jobId);
                } catch (java.util.concurrent.RejectedExecutionException e) {
                    events.publish(userId, "job", java.util.Map.of("type", "STEP_CHAT", "jobId", jobId,
                            "stepId", stepId, "status", "FAILED", "code", "JOB_QUEUE_FULL",
                            "message", "Trợ giảng đang bận. Em thử gửi lại sau nhé."));
                }
            }
        });
        return ResponseEntity.accepted().body(new JobAccepted(jobId));
    }

    public record JobAccepted(UUID jobId) { }
}
