package com.aistudyguide.services.attachment;

import com.aistudyguide.common.event.JobEventHub;
import com.aistudyguide.entity.assignment.Assignment;
import com.aistudyguide.entity.attachment.Attachment;
import com.aistudyguide.entity.attachment.AttachmentPage;
import com.aistudyguide.entity.attachment.AttachmentPage.Kind;
import com.aistudyguide.entity.attachment.AttachmentPage.TextMethod;
import com.aistudyguide.repo.assignment.AssignmentRepository;
import com.aistudyguide.repo.attachment.AttachmentPageRepository;
import com.aistudyguide.repo.attachment.AttachmentRepository;
import com.aistudyguide.repo.retrieval.ContentChunkStore;
import com.aistudyguide.services.attachment.VisionExtractor.Mode;
import com.aistudyguide.services.attachment.VisionExtractor.VisionResult;
import com.aistudyguide.services.llm.LlmException;
import com.aistudyguide.services.llm.ModelCapabilities;
import com.aistudyguide.services.llm.OpenRouterChatClient;
import com.aistudyguide.services.retrieval.EmbeddingService;
import com.aistudyguide.services.storage.StorageService;
import com.aistudyguide.services.storage.UploadProperties;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Worker that extracts and ingests one file:
 * <ol>
 *   <li>PDF: for each page -> text layer + image/drawing analysis -> {@link PageClassifier};
 *       scanned pages are rendered and transcribed with vision, pages with figures get them described with vision.</li>
 *   <li>Image: downscale if needed -> vision transcribes the assignment and describes figures.</li>
 *   <li>Save {@code attachment_pages}, merge the text into the draft prompt, chunk into {@code content_chunks}
 *       (full-text index immediately), then schedule embedding creation (pgvector).</li>
 * </ol>
 * Vision uses only the configured model; if it is missing or has no image support -> warn and ask the student to type the
 * text, never invent content.
 */
@Component
public class AttachmentProcessor {

    private static final Logger log = LoggerFactory.getLogger(AttachmentProcessor.class);
    static final float RENDER_DPI = 150f;
    static final Duration JOB_BUDGET = Duration.ofMinutes(5);

    static final String MSG_NOT_CONFIGURED =
            "Tệp có trang dạng ảnh hoặc hình vẽ nhưng tính năng AI đọc ảnh chưa được cấu hình. Em hãy gõ lại phần đó nhé.";
    static final String MSG_NOT_SUPPORTED =
            "Mô hình AI đang dùng không đọc được ảnh. Em hãy gõ lại phần chữ và mô tả hình nhé.";
    static final String MSG_QUOTA =
            "Em đã dùng hết lượt AI hôm nay nên một số trang chưa được đọc. Em có thể gõ lại hoặc thử lại vào ngày mai.";
    static final String MSG_PROVIDER =
            "Dịch vụ AI tạm thời không dùng được nên một số trang chưa được đọc. Em hãy gõ lại phần đó nhé.";
    static final String MSG_INJECTION =
            "Tệp có đoạn chữ giống câu lệnh dành cho AI. Hệ thống chỉ coi đó là nội dung đề, em kiểm tra lại giúp nhé.";
    static final String MSG_FAILED = "Không đọc được tệp này. Em hãy thử tệp khác hoặc gõ lại đề bài nhé.";

    private final AttachmentRepository attachments;
    private final AttachmentPageRepository pages;
    private final AssignmentRepository assignments;
    private final StorageService storage;
    private final VisionExtractor vision;
    private final OpenRouterChatClient chat;
    private final ModelCapabilities capabilities;
    private final ContentChunkStore chunks;
    private final EmbeddingService embeddings;
    private final AttachmentDrafts drafts;
    private final TransactionTemplate tx;
    private final Executor executor;
    private final UploadProperties uploadProperties;
    private final JobEventHub events;

    public AttachmentProcessor(AttachmentRepository attachments, AttachmentPageRepository pages,
                               AssignmentRepository assignments, StorageService storage, VisionExtractor vision,
                               OpenRouterChatClient chat, ModelCapabilities capabilities, ContentChunkStore chunks,
                               EmbeddingService embeddings, AttachmentDrafts drafts, TransactionTemplate tx,
                               @Qualifier("extractionExecutor") Executor executor, UploadProperties uploadProperties,
                               JobEventHub events) {
        this.attachments = attachments;
        this.pages = pages;
        this.assignments = assignments;
        this.storage = storage;
        this.vision = vision;
        this.chat = chat;
        this.capabilities = capabilities;
        this.chunks = chunks;
        this.embeddings = embeddings;
        this.drafts = drafts;
        this.tx = tx;
        this.executor = executor;
        this.uploadProperties = uploadProperties;
        this.events = events;
    }

    public void submit(UUID attachmentId) {
        try {
            executor.execute(() -> process(attachmentId));
        } catch (RejectedExecutionException e) {
            // Still PENDING in the DB -> the scheduled job will pick it up again.
            log.warn("Extraction queue full, attachment left pending");
        }
    }

    record Outcome(Attachment.ExtractionStatus status, List<AttachmentPage> pages, List<String> warnings) {
    }

    public void process(UUID attachmentId) {
        Integer claimed = tx.execute(s -> attachments.claimForProcessing(attachmentId));
        if (claimed == null || claimed == 0) {
            return;
        }
        Attachment attachment = attachments.findById(attachmentId).orElse(null);
        Assignment assignment = attachment == null ? null : assignments.findById(attachment.getAssignmentId()).orElse(null);
        if (attachment == null || assignment == null) {
            return;
        }
        long started = System.nanoTime();
        log.info("Extraction started: mediaType={}", attachment.getMediaType());
        Outcome outcome;
        try {
            byte[] bytes = storage.read(attachment.getStorageKey());
            VisionGate gate = new VisionGate();
            outcome = attachment.isPdf()
                    ? processPdf(attachment, assignment, bytes, gate)
                    : processImage(attachment, assignment, bytes, gate);
        } catch (Exception e) {
            log.warn("Extraction failed: error={}", e.getClass().getSimpleName());
            outcome = new Outcome(Attachment.ExtractionStatus.FAILED, List.of(), List.of(MSG_FAILED));
        }
        persist(attachmentId, assignment, outcome);
        log.info("Extraction finished: status={} pages={} warnings={} injectionSuspected={} durationMs={}",
                outcome.status(), outcome.pages().size(), outcome.warnings().size(),
                outcome.warnings().contains(MSG_INJECTION), (System.nanoTime() - started) / 1_000_000);
        events.publish(assignment.getUserId(), "job", java.util.Map.of("type", "INGESTION",
                "assignmentId", assignment.getId(), "attachmentId", attachmentId,
                "status", outcome.status().name()));
        embeddings.requestBackfill();
    }

    private Outcome processPdf(Attachment attachment, Assignment assignment, byte[] bytes, VisionGate gate)
            throws Exception {
        List<AttachmentPage> result = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        long deadline = System.nanoTime() + JOB_BUDGET.toNanos();
        try (PdfInspector pdf = PdfInspector.open(bytes)) {
            int pageCount = Math.min(pdf.pageCount(), uploadProperties.maxPdfPages());
            for (int i = 0; i < pageCount; i++) {
                if (System.nanoTime() > deadline) {
                    warnings.add("Các trang từ trang " + (i + 1) + " chưa được đọc vì xử lý quá lâu. Em hãy gõ bổ sung nhé.");
                    break;
                }
                final int index = i;
                int pageNo = i + 1;
                PdfInspector.PageAnalysis analysis = pdf.analyze(i);
                Kind kind = PageClassifier.classify(analysis, () -> pdf.inkRatio(index));
                log.info("Extraction page: page={}/{} kind={}", pageNo, pageCount, kind);
                switch (kind) {
                    case TEXT -> result.add(page(attachment, pageNo, Kind.TEXT, analysis.text(), TextMethod.TEXT_LAYER,
                            null, analysis));
                    case EMPTY -> result.add(page(attachment, pageNo, Kind.EMPTY, "", TextMethod.NONE, null, analysis));
                    case SCANNED -> {
                        Optional<VisionResult> vr = gate.call(Mode.TRANSCRIBE, assignment,
                                () -> pdf.renderPng(index, RENDER_DPI, ImagePreparer.MAX_DIMENSION_FOR_VISION),
                                "image/png", pageNo, warnings);
                        result.add(fromVision(attachment, pageNo, Kind.SCANNED, vr, analysis, warnings));
                    }
                    case MIXED -> {
                        Optional<VisionResult> vr = gate.call(Mode.DESCRIBE_FIGURES, assignment,
                                () -> pdf.renderPng(index, RENDER_DPI, ImagePreparer.MAX_DIMENSION_FOR_VISION),
                                "image/png", pageNo, warnings);
                        vr.ifPresent(v -> v.warnings().forEach(w -> warnings.add("Trang " + pageNo + ": " + w)));
                        result.add(page(attachment, pageNo, Kind.MIXED, analysis.text(), TextMethod.TEXT_LAYER,
                                vr.map(v -> AttachmentText.figures(v.figures())).orElse(null), analysis));
                    }
                    default -> throw new IllegalStateException("unexpected page kind");
                }
            }
        }
        return finish(result, warnings);
    }

    private Outcome processImage(Attachment attachment, Assignment assignment, byte[] bytes, VisionGate gate)
            throws Exception {
        List<String> warnings = new ArrayList<>();
        ImagePreparer.PreparedImage image = ImagePreparer.prepareForVision(bytes, attachment.getMediaType());
        Optional<VisionResult> vr = gate.call(Mode.TRANSCRIBE, assignment, image::bytes, image.mediaType(), 1, warnings);
        AttachmentPage page = fromVision(attachment, 1, Kind.IMAGE, vr, null, warnings);
        return finish(List.of(page), warnings);
    }

    private AttachmentPage fromVision(Attachment attachment, int pageNo, Kind kind, Optional<VisionResult> vr,
                                      PdfInspector.PageAnalysis analysis, List<String> warnings) {
        if (vr.isEmpty()) {
            return page(attachment, pageNo, kind, "", TextMethod.NONE, null, analysis);
        }
        VisionResult v = vr.get();
        v.warnings().forEach(w -> warnings.add("Trang " + pageNo + ": " + w));
        String figures = AttachmentText.figures(v.figures());
        if (!v.readable() || v.text().isBlank()) {
            warnings.add("Trang " + pageNo + " mờ hoặc không đọc được chữ. Em hãy chụp lại rõ hơn hoặc gõ lại trang này nhé.");
            return page(attachment, pageNo, kind, "", TextMethod.NONE, figures, analysis);
        }
        return page(attachment, pageNo, kind, v.text(), TextMethod.VISION, figures, analysis);
    }

    private static AttachmentPage page(Attachment attachment, int pageNo, Kind kind, String text, TextMethod method,
                                       String figures, PdfInspector.PageAnalysis analysis) {
        return new AttachmentPage(attachment.getId(), pageNo, kind, text, method, figures,
                analysis == null ? (kind == Kind.IMAGE ? 1 : 0) : analysis.imageCount(),
                analysis == null ? (kind == Kind.IMAGE ? 1.0 : 0.0) : analysis.imageCoverage());
    }

    private static Outcome finish(List<AttachmentPage> result, List<String> warnings) {
        String composed = AttachmentText.compose(result);
        if (InjectionHeuristics.looksLikeInstructions(composed)) {
            warnings.add(MSG_INJECTION);
        }
        Attachment.ExtractionStatus status = composed == null
                ? Attachment.ExtractionStatus.NEEDS_MANUAL_INPUT
                : Attachment.ExtractionStatus.DONE;
        return new Outcome(status, result, warnings);
    }

    private void persist(UUID attachmentId, Assignment assignment, Outcome outcome) {
        tx.executeWithoutResult(s -> {
            Attachment attachment = attachments.findById(attachmentId).orElse(null);
            if (attachment == null) {
                return; // the student deleted the file or assignment while it was being processed
            }
            pages.deleteByAttachmentId(attachmentId);
            List<AttachmentPage> saved = pages.saveAllAndFlush(outcome.pages());
            attachment.completeExtraction(outcome.status(), AttachmentText.compose(saved), outcome.warnings());
            attachments.saveAndFlush(attachment);
            chunks.replaceAttachmentChunks(assignment.getUserId(), assignment.getId(), attachmentId, saved);
            drafts.recompute(assignment.getId());
        });
    }

    @FunctionalInterface
    interface ImageSource {
        byte[] get() throws Exception;
    }

    /** Vision usage state within one job: check configuration/capability once, stop completely on unrecoverable errors. */
    private final class VisionGate {
        private Boolean available;
        private String blockedReason;

        Optional<VisionResult> call(Mode mode, Assignment assignment, ImageSource image, String mediaType, int pageNo,
                                    List<String> warnings) throws Exception {
            if (available == null) {
                if (!chat.isConfigured()) {
                    log.info("Vision unavailable: reason=not_configured");
                    block(MSG_NOT_CONFIGURED);
                } else if (capabilities.supportsImageInput().filter(v -> !v).isPresent()) {
                    log.warn("Vision unavailable: reason=model_without_image_input");
                    block(MSG_NOT_SUPPORTED);
                } else {
                    available = true;
                }
            }
            if (!available) {
                if (!warnings.contains(blockedReason)) {
                    warnings.add(blockedReason);
                }
                return Optional.empty();
            }
            try {
                return Optional.of(vision.extract(mode, assignment.getUserId(), assignment.getId(), image.get(), mediaType));
            } catch (LlmException e) {
                log.warn("Page not read by vision: page={} kind={}", pageNo, e.getKind());
                switch (e.getKind()) {
                    case QUOTA_EXCEEDED -> block(MSG_QUOTA);
                    case AUTH_ERROR, INSUFFICIENT_CREDITS, MODEL_UNAVAILABLE, NOT_CONFIGURED -> block(MSG_PROVIDER);
                    case BAD_REQUEST -> warnings.add("Trang " + pageNo + ": AI không xử lý được ảnh của trang này.");
                    case BAD_RESPONSE -> warnings.add("Trang " + pageNo + ": AI trả kết quả không hợp lệ, em kiểm tra lại trang này nhé.");
                    default -> warnings.add("Trang " + pageNo + ": dịch vụ AI đang bận nên chưa đọc được trang này.");
                }
                if (Boolean.FALSE.equals(available) && !warnings.contains(blockedReason)) {
                    warnings.add(blockedReason);
                }
                return Optional.empty();
            }
        }

        private void block(String reason) {
            available = false;
            blockedReason = reason;
        }
    }
}
