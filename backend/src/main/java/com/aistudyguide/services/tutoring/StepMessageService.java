package com.aistudyguide.services.tutoring;

import com.aistudyguide.common.event.JobEventHub;
import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.dto.request.SendMessageRequest;
import com.aistudyguide.dto.response.MessageView;
import com.aistudyguide.dto.response.PageResponse;
import com.aistudyguide.entity.assignment.Assignment;
import com.aistudyguide.entity.tutoring.Conversation;
import com.aistudyguide.entity.tutoring.Message;
import com.aistudyguide.repo.assignment.AssignmentRepository;
import com.aistudyguide.repo.roadmap.RoadmapRepository;
import com.aistudyguide.repo.roadmap.RoadmapStepRepository;
import com.aistudyguide.repo.tutoring.ConversationRepository;
import com.aistudyguide.repo.tutoring.MessageRepository;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Chat about an assignment step: check ownership, save the message, hand the work to the worker after commit. */
@Service
public class StepMessageService {

    private static final Logger log = LoggerFactory.getLogger(StepMessageService.class);

    private final RoadmapStepRepository steps;
    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final RoadmapRepository roadmaps;
    private final AssignmentRepository assignments;
    private final StepChatWorker worker;
    private final JobEventHub events;

    public StepMessageService(RoadmapStepRepository steps, ConversationRepository conversations,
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

    @Transactional(readOnly = true)
    public PageResponse<MessageView> history(UUID userId, UUID stepId, int page, int size) {
        steps.findOwned(stepId, userId).orElseThrow(ApiException::notFound);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), PageResponse.clampSize(size));
        return conversations.findByStepId(stepId)
                .map(c -> {
                    // Page 0 is the newest page; items inside a page go back to oldest first.
                    PageResponse<MessageView> p = PageResponse.from(
                            messages.findByConversationIdOrderByCreatedAtDescIdDesc(c.getId(), pageable), MessageView::from);
                    return new PageResponse<>(p.items().reversed(), p.page(), p.size(), p.totalItems(), p.totalPages());
                })
                .orElseGet(() -> new PageResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0));
    }

    @Transactional
    public UUID send(UUID userId, UUID stepId, SendMessageRequest request) {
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
                    log.info("Step chat job queued: jobId={} messageChars={}", jobId,
                            request.message().length());
                } catch (java.util.concurrent.RejectedExecutionException e) {
                    log.warn("Step chat job rejected: jobId={} reason=queue_full", jobId);
                    events.publish(userId, "job", java.util.Map.of("type", "STEP_CHAT", "jobId", jobId,
                            "stepId", stepId, "status", "FAILED", "code", "JOB_QUEUE_FULL",
                            "message", "Trợ giảng đang bận. Em thử gửi lại sau nhé."));
                }
            }
        });
        return jobId;
    }
}
