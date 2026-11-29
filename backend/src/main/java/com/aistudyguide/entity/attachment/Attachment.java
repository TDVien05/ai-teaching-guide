package com.aistudyguide.entity.attachment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * An image or PDF uploaded by a student. The original lives in private storage (not in the DB) and is deleted after
 * {@code expiresAt}; content extracted per page lives in {@link AttachmentPage} and is indexed for search.
 * The original file name is not stored (it may contain the student's real name).
 */
@Entity
@Table(name = "attachments")
public class Attachment {

    public enum ScanStatus { PENDING, CLEAN, REJECTED }

    public enum ExtractionStatus { PENDING, PROCESSING, DONE, NEEDS_MANUAL_INPUT, FAILED }

    private static final int MAX_WARNING_CHARS = 2000;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "assignment_id", nullable = false, updatable = false)
    private UUID assignmentId;

    @Column(name = "storage_key", nullable = false, length = 200, updatable = false)
    private String storageKey;

    @Column(name = "media_type", nullable = false, length = 100, updatable = false)
    private String mediaType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private Long sizeBytes;

    @Column(name = "page_count")
    private Integer pageCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "scan_status", nullable = false, length = 20)
    private ScanStatus scanStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "extraction_status", nullable = false, length = 30)
    private ExtractionStatus extractionStatus = ExtractionStatus.PENDING;

    @Column(name = "extracted_text", columnDefinition = "text")
    private String extractedText;

    @Column(name = "extraction_warning", length = MAX_WARNING_CHARS)
    private String extractionWarning;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "file_deleted_at")
    private Instant fileDeletedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Attachment() {
    }

    public Attachment(UUID assignmentId, String storageKey, String mediaType, long sizeBytes, Integer pageCount,
                      Instant expiresAt) {
        this.assignmentId = assignmentId;
        this.storageKey = storageKey;
        this.mediaType = mediaType;
        this.sizeBytes = sizeBytes;
        this.pageCount = pageCount;
        this.scanStatus = ScanStatus.CLEAN;
        this.expiresAt = expiresAt;
    }

    public void completeExtraction(ExtractionStatus status, String text, List<String> warnings) {
        this.extractionStatus = status;
        this.extractedText = text;
        this.extractionWarning = joinWarnings(warnings);
    }

    public void markFileDeleted(Instant now) {
        this.fileDeletedAt = now;
    }

    public List<String> warnings() {
        return extractionWarning == null ? List.of() : List.of(extractionWarning.split("\n"));
    }

    public static String joinWarnings(List<String> warnings) {
        if (warnings == null || warnings.isEmpty()) {
            return null;
        }
        List<String> kept = new ArrayList<>();
        int length = 0;
        for (String w : warnings.stream().distinct().toList()) {
            if (length + w.length() + 1 > MAX_WARNING_CHARS) {
                break;
            }
            kept.add(w);
            length += w.length() + 1;
        }
        return String.join("\n", kept);
    }

    public boolean isPdf() {
        return "application/pdf".equals(mediaType);
    }

    public UUID getId() { return id; }
    public UUID getAssignmentId() { return assignmentId; }
    public String getStorageKey() { return storageKey; }
    public String getMediaType() { return mediaType; }
    public Long getSizeBytes() { return sizeBytes; }
    public Integer getPageCount() { return pageCount; }
    public ScanStatus getScanStatus() { return scanStatus; }
    public ExtractionStatus getExtractionStatus() { return extractionStatus; }
    public String getExtractedText() { return extractedText; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getFileDeletedAt() { return fileDeletedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
