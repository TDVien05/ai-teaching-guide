package com.aistudyguide.services.attachment;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.dto.response.AttachmentView;
import com.aistudyguide.dto.response.PageView;
import com.aistudyguide.entity.assignment.Assignment;
import com.aistudyguide.entity.attachment.Attachment;
import com.aistudyguide.repo.assignment.AssignmentRepository;
import com.aistudyguide.repo.attachment.AttachmentPageRepository;
import com.aistudyguide.repo.attachment.AttachmentRepository;
import com.aistudyguide.repo.retrieval.ContentChunkStore;
import com.aistudyguide.services.storage.StorageCleanup;
import com.aistudyguide.services.storage.UploadProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/**
 * Accepts a file: check ownership, run it through {@link FileIntake} (size, real type, safety scan, PDF pages and
 * image dimensions, private storage) -> create a PENDING record -> process in the background after commit.
 */
@Service
public class AttachmentService {

    private static final Logger log = LoggerFactory.getLogger(AttachmentService.class);

    private final AssignmentRepository assignments;
    private final AttachmentRepository attachments;
    private final AttachmentPageRepository pages;
    private final FileIntake intake;
    private final StorageCleanup cleanup;
    private final AttachmentProcessor processor;
    private final AttachmentDrafts drafts;
    private final ContentChunkStore chunks;
    private final UploadProperties properties;
    private final Clock clock = Clock.systemUTC();

    public AttachmentService(AssignmentRepository assignments, AttachmentRepository attachments,
                             AttachmentPageRepository pages, FileIntake intake, StorageCleanup cleanup,
                             AttachmentProcessor processor, AttachmentDrafts drafts,
                             ContentChunkStore chunks, UploadProperties properties) {
        this.assignments = assignments;
        this.attachments = attachments;
        this.pages = pages;
        this.intake = intake;
        this.cleanup = cleanup;
        this.processor = processor;
        this.drafts = drafts;
        this.chunks = chunks;
        this.properties = properties;
    }

    @Transactional
    public AttachmentView upload(UUID userId, UUID assignmentId, MultipartFile file) {
        Assignment assignment = assignments.findByIdAndUserId(assignmentId, userId).orElseThrow(ApiException::notFound);
        if (assignment.getInputType() == Assignment.InputType.TEXT) {
            throw ApiException.conflict("INPUT_TYPE_MISMATCH",
                    "Bài này nhập đề bằng chữ. Em hãy tạo bài mới và chọn tải ảnh/PDF nhé.");
        }
        if (assignment.getStatus() != Assignment.Status.DRAFT) {
            throw ApiException.conflict("ASSIGNMENT_NOT_DRAFT",
                    "Đề bài đã được xác nhận nên không thêm tệp được nữa. Em hãy tạo bài mới nhé.");
        }
        if (attachments.countByAssignmentId(assignmentId) >= properties.maxFilesPerAssignment()) {
            throw ApiException.conflict("TOO_MANY_FILES",
                    "Mỗi bài chỉ tải được tối đa " + properties.maxFilesPerAssignment() + " tệp.");
        }
        FileIntake.StoredFile stored = intake.accept(file, new FileIntake.Limits(
                properties.maxFileBytes(), properties.maxFileMb(), properties.maxPdfPages()), FileIntake.ANY_KIND);
        Attachment saved = attachments.saveAndFlush(new Attachment(assignmentId, stored.storageKey(), stored.mediaType(),
                stored.sizeBytes(), stored.pageCount(),
                Instant.now(clock).plus(Duration.ofDays(properties.retentionDays()))));
        UUID id = saved.getId();
        log.info("Attachment accepted: mediaType={} bytes={} pages={}", stored.mediaType(), stored.sizeBytes(),
                stored.pageCount());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                processor.submit(id);
            }
        });
        return view(saved);
    }

    @Transactional(readOnly = true)
    public List<AttachmentView> list(UUID userId, UUID assignmentId) {
        assignments.findByIdAndUserId(assignmentId, userId).orElseThrow(ApiException::notFound);
        return attachments.findByAssignmentIdOrderByCreatedAtAsc(assignmentId).stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public List<AttachmentView> listInternal(UUID assignmentId) {
        return attachments.findByAssignmentIdOrderByCreatedAtAsc(assignmentId).stream().map(this::view).toList();
    }

    @Transactional
    public void delete(UUID userId, UUID assignmentId, UUID attachmentId) {
        assignments.findByIdAndUserId(assignmentId, userId).orElseThrow(ApiException::notFound);
        Attachment attachment = attachments.findByIdAndAssignmentId(attachmentId, assignmentId)
                .orElseThrow(ApiException::notFound);
        String key = attachment.getFileDeletedAt() == null ? attachment.getStorageKey() : null;
        attachments.delete(attachment); // cascade: attachment_pages, content_chunks
        attachments.flush();
        drafts.recompute(assignmentId);
        log.info("Attachment deleted");
        if (key != null) {
            cleanup.deleteAfterCommit(List.of(key));
        }
    }

    public boolean anyInProgress(UUID assignmentId) {
        return attachments.findByAssignmentIdOrderByCreatedAtAsc(assignmentId).stream()
                .anyMatch(a -> a.getExtractionStatus() == Attachment.ExtractionStatus.PENDING
                        || a.getExtractionStatus() == Attachment.ExtractionStatus.PROCESSING);
    }

    private AttachmentView view(Attachment a) {
        List<PageView> pageViews = pages.findByAttachmentIdOrderByPageNumber(a.getId()).stream().map(PageView::from).toList();
        ContentChunkStore.ChunkStats stats = a.getId() == null
                ? new ContentChunkStore.ChunkStats(0, 0)
                : chunks.statsForAttachment(a.getId());
        return new AttachmentView(a.getId(), a.getMediaType(), a.getSizeBytes(), a.getPageCount(), a.getScanStatus(),
                a.getExtractionStatus(), a.warnings(), pageViews, stats.total(), stats.embedded(),
                a.getFileDeletedAt() != null, a.getExpiresAt(), a.getCreatedAt());
    }
}
