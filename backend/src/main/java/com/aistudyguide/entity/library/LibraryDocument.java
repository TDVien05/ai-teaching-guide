package com.aistudyguide.entity.library;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/** A document uploaded by an admin, with its processing progress. Unlike student attachments it has no retention period. */
@Entity
@Table(name = "library_documents")
public class LibraryDocument {

    public enum Status { PROCESSING, READY, FAILED }

    /** The second phase, which starts once the file is stored ({@link Status#READY}). */
    public enum GraphStatus { NOT_STARTED, QUEUED, PROCESSING, READY, FAILED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false)
    private Integer grade;

    /** Empty until processing succeeds, like the page count and storage key. */
    @Column(name = "media_type", length = 100)
    private String mediaType;

    @Column(name = "size_bytes", nullable = false)
    private Long sizeBytes;

    @Column(name = "page_count")
    private Integer pageCount;

    @Column(name = "storage_key", length = 36)
    private String storageKey;

    @Column(name = "uploaded_by")
    private UUID uploadedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PROCESSING;

    @Column(name = "steps_done", nullable = false)
    private Integer stepsDone;

    /** The running step, or the one that failed. Empty when the document is ready. */
    @Enumerated(EnumType.STRING)
    @Column(name = "current_step", length = 30)
    private UploadStep currentStep;

    @Column(name = "error_code", length = 50)
    private String errorCode;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Enumerated(EnumType.STRING)
    @Column(name = "graph_status", nullable = false, length = 20)
    private GraphStatus graphStatus = GraphStatus.NOT_STARTED;

    @Enumerated(EnumType.STRING)
    @Column(name = "graph_step", length = 30)
    private GraphStep graphStep;

    @Column(name = "graph_steps_done", nullable = false)
    private Integer graphStepsDone = 0;

    @Column(name = "graph_pages_done", nullable = false)
    private Integer graphPagesDone = 0;

    @Column(name = "graph_error_code", length = 50)
    private String graphErrorCode;

    @Column(name = "graph_error_message", length = 500)
    private String graphErrorMessage;

    /** True once Neo4j may hold nodes of this document. */
    @Column(name = "graph_written", nullable = false)
    private boolean graphWritten;

    @Column(name = "graph_lesson_count")
    private Integer graphLessonCount;

    @Column(name = "graph_text_count")
    private Integer graphTextCount;

    @Column(name = "graph_exercise_count")
    private Integer graphExerciseCount;

    @Column(name = "graph_dropped_count")
    private Integer graphDroppedCount;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected LibraryDocument() {
    }

    /** A received file that still has to be processed: the first step is done. */
    public LibraryDocument(String title, int grade, long sizeBytes, UUID uploadedBy) {
        this.title = title;
        this.grade = grade;
        this.sizeBytes = sizeBytes;
        this.uploadedBy = uploadedBy;
        this.stepsDone = 1;
        this.currentStep = UploadStep.values()[1];
    }

    /** Marks the current step done and moves to the next one. */
    public void advance() {
        stepsDone++;
        currentStep = UploadStep.values()[stepsDone];
    }

    public void complete(String storageKey, String mediaType, int pageCount) {
        this.storageKey = storageKey;
        this.mediaType = mediaType;
        this.pageCount = pageCount;
        this.status = Status.READY;
        this.stepsDone = UploadStep.values().length;
        this.currentStep = null;
    }

    /** Keeps the current step, so the admin sees where processing stopped. */
    public void fail(String errorCode, String errorMessage) {
        this.status = Status.FAILED;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
    }

    public boolean isGraphRunning() {
        return graphStatus == GraphStatus.QUEUED || graphStatus == GraphStatus.PROCESSING;
    }

    public boolean canBuildGraph() {
        return status == Status.READY && (graphStatus == GraphStatus.NOT_STARTED || graphStatus == GraphStatus.FAILED);
    }

    public void graphQueued() {
        graphStatus = GraphStatus.QUEUED;
        graphStep = GraphStep.TRANSCRIBE;
        graphStepsDone = 0;
        graphErrorCode = null;
        graphErrorMessage = null;
    }

    /** The graph cannot be built here (not configured); the note says why. */
    public void graphNotStarted(String code, String message) {
        graphStatus = GraphStatus.NOT_STARTED;
        graphStep = null;
        graphStepsDone = 0;
        graphErrorCode = code;
        graphErrorMessage = message;
    }

    public void graphStarted(GraphStep step) {
        graphStatus = GraphStatus.PROCESSING;
        graphStep = step;
        graphStepsDone = step.ordinal();
    }

    public void graphPages(int done) {
        graphPagesDone = done;
    }

    public void graphWriting() {
        graphWritten = true;
    }

    public void graphReady(int lessons, int texts, int exercises, int dropped) {
        graphStatus = GraphStatus.READY;
        graphStep = null;
        graphStepsDone = GraphStep.values().length;
        graphLessonCount = lessons;
        graphTextCount = texts;
        graphExerciseCount = exercises;
        graphDroppedCount = dropped;
    }

    /** Keeps the current step, so the admin sees where it stopped. */
    public void graphFailed(String code, String message) {
        graphStatus = GraphStatus.FAILED;
        graphErrorCode = code;
        graphErrorMessage = message;
    }

    public GraphStatus getGraphStatus() { return graphStatus; }
    public GraphStep getGraphStep() { return graphStep; }
    public Integer getGraphStepsDone() { return graphStepsDone; }
    public Integer getGraphPagesDone() { return graphPagesDone; }
    public String getGraphErrorCode() { return graphErrorCode; }
    public String getGraphErrorMessage() { return graphErrorMessage; }
    public boolean isGraphWritten() { return graphWritten; }
    public Integer getGraphLessonCount() { return graphLessonCount; }
    public Integer getGraphTextCount() { return graphTextCount; }
    public Integer getGraphExerciseCount() { return graphExerciseCount; }
    public Integer getGraphDroppedCount() { return graphDroppedCount; }

    public UUID getId() { return id; }
    public String getTitle() { return title; }
    public Integer getGrade() { return grade; }
    public String getMediaType() { return mediaType; }
    public Long getSizeBytes() { return sizeBytes; }
    public Integer getPageCount() { return pageCount; }
    public String getStorageKey() { return storageKey; }
    public UUID getUploadedBy() { return uploadedBy; }
    public Status getStatus() { return status; }
    public Integer getStepsDone() { return stepsDone; }
    public UploadStep getCurrentStep() { return currentStep; }
    public String getErrorCode() { return errorCode; }
    public String getErrorMessage() { return errorMessage; }
    public Instant getCreatedAt() { return createdAt; }
}
