package com.aistudyguide.entity.library;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

/** The transcription of one page of an admin document. Never logged or returned by the API. */
@Entity
@Table(name = "library_pages")
public class LibraryPage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "page_number", nullable = false)
    private Integer pageNumber;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    @Column(nullable = false, length = 120)
    private String model;

    @Column(name = "prompt_version", nullable = false, length = 30)
    private String promptVersion;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LibraryPage() {
    }

    public LibraryPage(UUID documentId, int pageNumber, String content, String model, String promptVersion) {
        this.documentId = documentId;
        this.pageNumber = pageNumber;
        this.content = content;
        this.model = model;
        this.promptVersion = promptVersion;
    }

    public Integer getPageNumber() { return pageNumber; }
    public String getContent() { return content; }
    public String getModel() { return model; }
    public String getPromptVersion() { return promptVersion; }
}
