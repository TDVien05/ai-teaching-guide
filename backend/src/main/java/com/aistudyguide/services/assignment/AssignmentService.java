package com.aistudyguide.services.assignment;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.common.lib.TextNormalizer;
import com.aistudyguide.dto.request.ConfirmPromptRequest;
import com.aistudyguide.dto.request.CreateAssignmentRequest;
import com.aistudyguide.dto.response.AssignmentDetail;
import com.aistudyguide.dto.response.AssignmentSummary;
import com.aistudyguide.dto.response.AttachmentView;
import com.aistudyguide.dto.response.ExtractionView;
import com.aistudyguide.dto.response.PageResponse;
import com.aistudyguide.dto.response.ProgressSummary;
import com.aistudyguide.dto.response.RoadmapView;
import com.aistudyguide.dto.response.StepView;
import com.aistudyguide.entity.assignment.Assignment;
import com.aistudyguide.entity.attachment.Attachment;
import com.aistudyguide.entity.progress.StepProgress;
import com.aistudyguide.entity.roadmap.Roadmap;
import com.aistudyguide.entity.roadmap.RoadmapStep;
import com.aistudyguide.repo.assignment.AssignmentRepository;
import com.aistudyguide.repo.attachment.AttachmentRepository;
import com.aistudyguide.repo.progress.StepProgressRepository;
import com.aistudyguide.repo.retrieval.ContentChunkStore;
import com.aistudyguide.repo.roadmap.RoadmapRepository;
import com.aistudyguide.repo.roadmap.RoadmapStepRepository;
import com.aistudyguide.services.attachment.AttachmentService;
import com.aistudyguide.services.retrieval.EmbeddingService;
import com.aistudyguide.services.roadmap.RoadmapDraft;
import com.aistudyguide.services.roadmap.RoadmapGenerator;
import com.aistudyguide.services.roadmap.RoadmapPersistenceService;
import com.aistudyguide.services.storage.StorageCleanup;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class AssignmentService {

    private static final Logger log = LoggerFactory.getLogger(AssignmentService.class);

    private static final Pattern IDEMPOTENCY_KEY = Pattern.compile("[A-Za-z0-9-]{8,64}");
    private static final String DEFAULT_TITLE = "Bài tập mới";

    private final AssignmentRepository assignments;
    private final RoadmapRepository roadmaps;
    private final RoadmapStepRepository steps;
    private final StepProgressRepository progress;
    private final RoadmapGenerator roadmapGenerator;
    private final RoadmapPersistenceService roadmapPersistence;
    private final AttachmentService attachmentService;
    private final AttachmentRepository attachments;
    private final ContentChunkStore chunks;
    private final EmbeddingService embeddings;
    private final StorageCleanup storageCleanup;
    private final Clock clock;

    public AssignmentService(AssignmentRepository assignments, RoadmapRepository roadmaps,
                             RoadmapStepRepository steps, StepProgressRepository progress,
                             RoadmapGenerator roadmapGenerator, RoadmapPersistenceService roadmapPersistence,
                             AttachmentService attachmentService,
                             AttachmentRepository attachments, ContentChunkStore chunks,
                             EmbeddingService embeddings, StorageCleanup storageCleanup) {
        this.assignments = assignments;
        this.roadmaps = roadmaps;
        this.steps = steps;
        this.progress = progress;
        this.roadmapGenerator = roadmapGenerator;
        this.roadmapPersistence = roadmapPersistence;
        this.attachmentService = attachmentService;
        this.attachments = attachments;
        this.chunks = chunks;
        this.embeddings = embeddings;
        this.storageCleanup = storageCleanup;
        this.clock = Clock.systemUTC();
    }

    public record CreateResult(AssignmentDetail assignment, boolean created) {
    }

    @Transactional
    public CreateResult create(UUID userId, CreateAssignmentRequest request, String idempotencyKey) {
        String key = validIdempotencyKey(idempotencyKey);
        if (key != null) {
            Optional<Assignment> existing = assignments.findByUserIdAndIdempotencyKey(userId, key);
            if (existing.isPresent()) {
                return new CreateResult(toDetail(existing.get(), userId), false);
            }
        }
        String prompt = null;
        if (request.inputType() == Assignment.InputType.TEXT) {
            prompt = TextNormalizer.normalizeOrNull(request.promptText());
            if (prompt == null) {
                throw ApiException.badRequest("PROMPT_REQUIRED", "Em cần nhập nội dung đề bài.");
            }
        }
        // IMAGE/PDF: the draft prompt is filled in gradually as uploaded files finish being read.
        String title = TextNormalizer.normalizeOrNull(request.title());
        Assignment assignment = new Assignment(userId, Subjects.normalize(request.subject()), request.grade(),
                title == null ? DEFAULT_TITLE : title, request.inputType(), prompt, key);
        Assignment created = assignments.saveAndFlush(assignment);
        log.info("Assignment created: inputType={}", created.getInputType());
        return new CreateResult(toDetail(created, userId), true);
    }

    @Transactional(readOnly = true)
    public PageResponse<AssignmentSummary> list(UUID userId, String subject, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), PageResponse.clampSize(size));
        String filter = TextNormalizer.normalizeOrNull(subject);
        Page<Assignment> result = filter == null
                ? assignments.findByUserIdOrderByUpdatedAtDesc(userId, pageable)
                : assignments.findByUserIdAndSubjectOrderByUpdatedAtDesc(userId, Subjects.normalize(filter), pageable);

        List<UUID> ids = result.getContent().stream().map(Assignment::getId).toList();
        Map<UUID, ProgressSummary> counts = ids.isEmpty() ? Map.of() : assignments.progressCounts(userId, ids).stream()
                .collect(Collectors.toMap(AssignmentRepository.ProgressCounts::getAssignmentId,
                        c -> new ProgressSummary(c.getTotalSteps(), c.getCompletedSteps(), c.getHintsRequested())));

        return PageResponse.from(result, a -> new AssignmentSummary(a.getId(), a.getTitle(), a.getSubject(),
                a.getGrade(), a.getInputType(), a.getStatus(), counts.getOrDefault(a.getId(), ProgressSummary.EMPTY),
                a.getCreatedAt(), a.getUpdatedAt()));
    }

    @Transactional(readOnly = true)
    public AssignmentDetail get(UUID userId, UUID assignmentId) {
        return toDetail(owned(userId, assignmentId), userId);
    }

    @Transactional(readOnly = true)
    public ExtractionView extraction(UUID userId, UUID assignmentId) {
        Assignment assignment = owned(userId, assignmentId);
        List<AttachmentView> files = attachmentService.listInternal(assignmentId);
        boolean processing = files.stream().anyMatch(f ->
                f.extractionStatus() == Attachment.ExtractionStatus.PENDING
                        || f.extractionStatus() == Attachment.ExtractionStatus.PROCESSING);
        List<String> warnings = new java.util.ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            String prefix = files.size() > 1 ? "Tệp " + (i + 1) + ": " : "";
            files.get(i).warnings().forEach(w -> warnings.add(prefix + w));
        }
        String text = assignment.getDraftPromptText();
        if (text != null && text.length() > CreateAssignmentRequest.MAX_PROMPT_CHARS) {
            warnings.add("Nội dung đọc được dài hơn " + CreateAssignmentRequest.MAX_PROMPT_CHARS
                    + " ký tự. Em hãy giữ lại phần đề cần làm thôi nhé.");
        }
        return new ExtractionView(assignment.getId(), assignment.getInputType(), text, warnings,
                !assignment.isConfirmed(), processing, files);
    }

    @Transactional
    public AssignmentDetail confirmPrompt(UUID userId, UUID assignmentId, ConfirmPromptRequest request) {
        Assignment assignment = owned(userId, assignmentId);
        if (assignment.getStatus() == Assignment.Status.ROADMAP_READY) {
            throw ApiException.conflict("ROADMAP_ALREADY_CREATED",
                    "Bài này đã có lộ trình. Nếu đề khác, em hãy tạo bài tập mới nhé.");
        }
        if (attachmentService.anyInProgress(assignmentId)) {
            throw ApiException.conflict("EXTRACTION_IN_PROGRESS",
                    "Hệ thống vẫn đang đọc tệp của em. Em đợi một chút rồi xác nhận nhé.");
        }
        String prompt = TextNormalizer.normalizeOrNull(request.promptText());
        if (prompt == null) {
            throw ApiException.badRequest("PROMPT_REQUIRED", "Em cần nhập nội dung đề bài.");
        }
        if (request.subject() != null) {
            assignment.setSubject(Subjects.normalize(request.subject()));
        }
        if (request.grade() != null) {
            assignment.setGrade(request.grade());
        }
        assignment.confirmPrompt(prompt, Instant.now(clock));
        Assignment saved = assignments.saveAndFlush(assignment);
        // Index the confirmed prompt (full-text immediately, embedding in the background after commit).
        chunks.replacePromptChunks(userId, assignmentId, saved.getTitle(), saved.getConfirmedPromptText());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                embeddings.requestBackfill();
            }
        });
        log.info("Assignment prompt confirmed: promptChars={}", prompt.length());
        return toDetail(saved, userId);
    }

    /**
     * Creates a roadmap. Phase 1 only checks preconditions; calling OpenRouter and validating schema/leakage
     * are added in Phase 2. Never returns a fake roadmap.
     */
    public AssignmentDetail requestRoadmap(UUID userId, UUID assignmentId) {
        Assignment assignment = owned(userId, assignmentId);
        if (!assignment.isConfirmed()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INPUT_NEEDS_CONFIRMATION",
                    "Em hãy kiểm tra và xác nhận lại nội dung đề bài nhé.");
        }
        if (roadmaps.findByAssignmentIdAndStatus(assignmentId, Roadmap.Status.ACTIVE).isPresent()) {
            return get(userId, assignmentId);
        }
        log.info("Roadmap requested");
        RoadmapDraft draft = roadmapGenerator.generate(userId, assignment);
        roadmapPersistence.save(userId, assignmentId, draft);
        return get(userId, assignmentId);
    }

    @Transactional
    public void delete(UUID userId, UUID assignmentId) {
        // Database cascades delete the roadmap, steps, progress, conversations, attachments, pages, chunks and vectors.
        Assignment assignment = owned(userId, assignmentId);
        List<String> fileKeys = attachments.findLiveKeysByAssignment(assignmentId);
        assignments.delete(assignment);
        storageCleanup.deleteAfterCommit(fileKeys);
        log.info("Assignment deleted: files={}", fileKeys.size());
    }

    private Assignment owned(UUID userId, UUID assignmentId) {
        return assignments.findByIdAndUserId(assignmentId, userId).orElseThrow(ApiException::notFound);
    }

    private AssignmentDetail toDetail(Assignment a, UUID userId) {
        RoadmapView roadmap = roadmaps.findByAssignmentIdAndStatus(a.getId(), Roadmap.Status.ACTIVE)
                .map(r -> toRoadmapView(r, userId))
                .orElse(null);
        return new AssignmentDetail(a.getId(), a.getTitle(), a.getSubject(), a.getGrade(), a.getInputType(),
                a.getStatus(), a.getDraftPromptText(), a.getConfirmedPromptText(), a.getConfirmedAt(),
                a.getCreatedAt(), a.getUpdatedAt(), roadmap);
    }

    private RoadmapView toRoadmapView(Roadmap roadmap, UUID userId) {
        List<RoadmapStep> roadmapSteps = steps.findByRoadmapIdOrderBySortOrder(roadmap.getId());
        Map<UUID, StepProgress> byStep = progress.findByUserIdAndStepIdIn(userId,
                        roadmapSteps.stream().map(RoadmapStep::getId).toList()).stream()
                .collect(Collectors.toMap(StepProgress::getStepId, Function.identity()));
        List<StepView> views = roadmapSteps.stream().map(s -> {
            StepProgress p = byStep.get(s.getId());
            return new StepView(s.getId(), s.getSortOrder(), s.getTitle(), s.getObjective(), s.getStudentAction(),
                    s.getGuidingQuestion(), s.getSelfCheck(),
                    p == null ? StepProgress.Status.NOT_STARTED : p.getStatus(),
                    p == null ? 0 : p.getHintLevel(),
                    p == null ? 0 : p.getHintsRequested(),
                    p == null ? null : p.getCompletedAt());
        }).toList();
        return new RoadmapView(roadmap.getId(), roadmap.getSchemaVersion(), roadmap.getTopic(),
                roadmap.getLearningGoal(), roadmap.getVersion(), roadmap.getCreatedAt(), views);
    }

    private static String validIdempotencyKey(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        if (!IDEMPOTENCY_KEY.matcher(key).matches()) {
            throw ApiException.badRequest("INVALID_IDEMPOTENCY_KEY", "Idempotency-Key không hợp lệ.");
        }
        return key;
    }
}
