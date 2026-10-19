package com.aistudyguide.attachment;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AttachmentDtos {

    private AttachmentDtos() {
    }

    public record PageView(int pageNumber, AttachmentPage.Kind kind, AttachmentPage.TextMethod textMethod,
                           boolean hasFigures, int charCount) {
        static PageView from(AttachmentPage p) {
            return new PageView(p.getPageNumber(), p.getKind(), p.getTextMethod(),
                    p.getFigureDescription() != null && !p.getFigureDescription().isBlank(), p.getText().length());
        }
    }

    /** Thông tin tệp cho học sinh. Không có tên tệp gốc, không có storage key. */
    public record AttachmentView(UUID id, String mediaType, long sizeBytes, Integer pageCount,
                                 Attachment.ScanStatus scanStatus, Attachment.ExtractionStatus extractionStatus,
                                 List<String> warnings, List<PageView> pages, long chunks, long chunksEmbedded,
                                 boolean fileDeleted, Instant expiresAt, Instant createdAt) {
    }
}
