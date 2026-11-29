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
import com.aistudyguide.services.storage.StorageService;
import com.aistudyguide.services.storage.UploadProperties;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/**
 * Accepts a file: check ownership, size, real file type (magic bytes), scan for dangerous content, PDF page count and
 * image dimensions -> save to private storage -> create a PENDING record -> process in the background after commit.
 */
@Service
public class AttachmentService {

    private final AssignmentRepository assignments;
    private final AttachmentRepository attachments;
    private final AttachmentPageRepository pages;
    private final StorageService storage;
    private final StorageCleanup cleanup;
    private final MalwareScanner scanner;
    private final AttachmentProcessor processor;
    private final AttachmentDrafts drafts;
    private final ContentChunkStore chunks;
    private final UploadProperties properties;
    private final Clock clock = Clock.systemUTC();

    public AttachmentService(AssignmentRepository assignments, AttachmentRepository attachments,
                             AttachmentPageRepository pages, StorageService storage, StorageCleanup cleanup,
                             MalwareScanner scanner, AttachmentProcessor processor, AttachmentDrafts drafts,
                             ContentChunkStore chunks, UploadProperties properties) {
        this.assignments = assignments;
        this.attachments = attachments;
        this.pages = pages;
        this.storage = storage;
        this.cleanup = cleanup;
        this.scanner = scanner;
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
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("EMPTY_FILE", "Tệp rỗng. Em hãy chọn tệp khác nhé.");
        }
        if (file.getSize() > properties.maxFileBytes()) {
            throw tooLarge();
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("UPLOAD_FAILED", "Tải tệp chưa thành công. Em thử lại nhé.");
        }

        FileTypeSniffer.DetectedType type = FileTypeSniffer.detect(bytes).orElseThrow(() ->
                new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_FILE_TYPE",
                        "Chỉ hỗ trợ ảnh JPG, PNG, WEBP hoặc tệp PDF."));
        MalwareScanner.Verdict verdict = scanner.scan(bytes, type);
        if (!verdict.clean()) {
            throw unprocessable("FILE_REJECTED", "Tệp có thành phần không an toàn (ví dụ mã chạy tự động) nên không được tải lên.");
        }
        Integer pageCount = type.kind() == FileTypeSniffer.Kind.PDF ? checkPdf(bytes) : checkImage(bytes);

        String key;
        try {
            key = storage.store(bytes);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "STORAGE_UNAVAILABLE",
                    "Hệ thống chưa lưu được tệp. Em thử lại sau ít phút nhé.");
        }
        // On rollback, delete the file just written so no orphan is left behind.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    cleanup.deleteNow(List.of(key));
                }
            }
        });
        Attachment saved = attachments.saveAndFlush(new Attachment(assignmentId, key, type.mediaType(), bytes.length,
                pageCount, Instant.now(clock).plus(Duration.ofDays(properties.retentionDays()))));
        UUID id = saved.getId();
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

    private Integer checkPdf(byte[] bytes) {
        try (PdfInspector pdf = PdfInspector.open(bytes)) {
            if (pdf.hasActiveContent()) {
                throw unprocessable("FILE_REJECTED",
                        "Tệp có thành phần không an toàn (ví dụ mã chạy tự động) nên không được tải lên.");
            }
            int count = pdf.pageCount();
            if (count == 0) {
                throw unprocessable("FILE_CORRUPTED", "Không mở được tệp này. Em thử tệp khác nhé.");
            }
            if (count > properties.maxPdfPages()) {
                throw unprocessable("PDF_TOO_MANY_PAGES",
                        "PDF có " + count + " trang, tối đa " + properties.maxPdfPages() + " trang. Em hãy tách bớt nhé.");
            }
            return count;
        } catch (PdfInspector.InvalidPdfException e) {
            throw "PDF_ENCRYPTED".equals(e.getCode())
                    ? unprocessable("PDF_ENCRYPTED", "PDF đang đặt mật khẩu. Em hãy dùng bản không có mật khẩu nhé.")
                    : unprocessable("FILE_CORRUPTED", "Không mở được tệp này. Em thử tệp khác nhé.");
        } catch (IOException e) {
            throw unprocessable("FILE_CORRUPTED", "Không mở được tệp này. Em thử tệp khác nhé.");
        }
    }

    private static Integer checkImage(byte[] bytes) {
        try {
            ImagePreparer.validate(bytes);
            return 1;
        } catch (ImagePreparer.InvalidImageException e) {
            throw switch (e.getCode()) {
                case "IMAGE_TOO_LARGE" -> unprocessable("IMAGE_TOO_LARGE", "Ảnh có độ phân giải quá lớn. Em hãy chụp lại hoặc thu nhỏ ảnh nhé.");
                case "IMAGE_TOO_SMALL" -> unprocessable("IMAGE_TOO_SMALL", "Ảnh quá nhỏ để đọc được chữ.");
                default -> unprocessable("FILE_CORRUPTED", "Không mở được ảnh này. Em thử ảnh khác nhé.");
            };
        }
    }

    private ApiException tooLarge() {
        return new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "PAYLOAD_TOO_LARGE",
                "Tệp quá lớn (tối đa " + properties.maxFileMb() + " MB). Em hãy chọn tệp nhỏ hơn nhé.");
    }

    private static ApiException unprocessable(String code, String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, code, message);
    }
}
