package com.aistudyguide.entity.attachment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

/** Content extracted from one page (an image is 1 page), plus descriptions of drawings or diagrams if any. */
@Entity
@Table(name = "attachment_pages")
public class AttachmentPage {

    public enum Kind { TEXT, SCANNED, MIXED, IMAGE, EMPTY }

    public enum TextMethod { TEXT_LAYER, VISION, NONE }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "attachment_id", nullable = false, updatable = false)
    private UUID attachmentId;

    @Column(name = "page_number", nullable = false, updatable = false)
    private Integer pageNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Kind kind;

    @Column(nullable = false, columnDefinition = "text")
    private String text;

    @Enumerated(EnumType.STRING)
    @Column(name = "text_method", nullable = false, length = 20)
    private TextMethod textMethod;

    @Column(name = "figure_description", columnDefinition = "text")
    private String figureDescription;

    @Column(name = "image_count", nullable = false)
    private Integer imageCount;

    @Column(name = "image_coverage", nullable = false, precision = 5, scale = 4)
    private BigDecimal imageCoverage;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AttachmentPage() {
    }

    public AttachmentPage(UUID attachmentId, int pageNumber, Kind kind, String text, TextMethod textMethod,
                          String figureDescription, int imageCount, double imageCoverage) {
        this.attachmentId = attachmentId;
        this.pageNumber = pageNumber;
        this.kind = kind;
        this.text = text == null ? "" : text;
        this.textMethod = textMethod;
        this.figureDescription = figureDescription;
        this.imageCount = imageCount;
        this.imageCoverage = BigDecimal.valueOf(Math.min(1.0, Math.max(0.0, imageCoverage)))
                .setScale(4, RoundingMode.HALF_UP);
    }

    public UUID getId() { return id; }
    public UUID getAttachmentId() { return attachmentId; }
    public Integer getPageNumber() { return pageNumber; }
    public Kind getKind() { return kind; }
    public String getText() { return text; }
    public TextMethod getTextMethod() { return textMethod; }
    public String getFigureDescription() { return figureDescription; }
    public Integer getImageCount() { return imageCount; }
    public BigDecimal getImageCoverage() { return imageCoverage; }
}
