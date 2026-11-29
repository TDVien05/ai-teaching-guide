package com.aistudyguide.dto.response;

import com.aistudyguide.entity.attachment.Attachment;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** File information shown to the student. No original file name and no storage key. */
public record AttachmentView(UUID id, String mediaType, long sizeBytes, Integer pageCount,
                             Attachment.ScanStatus scanStatus, Attachment.ExtractionStatus extractionStatus,
                             List<String> warnings, List<PageView> pages, long chunks, long chunksEmbedded,
                             boolean fileDeleted, Instant expiresAt, Instant createdAt) {
}
