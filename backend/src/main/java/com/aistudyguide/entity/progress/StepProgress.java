package com.aistudyguide.entity.progress;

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
import org.hibernate.annotations.UpdateTimestamp;

/** Progress marked BY the student. {@code COMPLETED_BY_STUDENT} does not mean the AI verified it (PROJECT.md §4.2). */
@Entity
@Table(name = "step_progress")
public class StepProgress {

    public enum Status { NOT_STARTED, IN_PROGRESS, COMPLETED_BY_STUDENT }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "step_id", nullable = false, updatable = false)
    private UUID stepId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Status status = Status.NOT_STARTED;

    // Written only by StepProgressRepository.recordHint, so a status change never writes an old count back.
    @Column(name = "hint_level", nullable = false, updatable = false)
    private Integer hintLevel = 0;

    @Column(name = "hints_requested", nullable = false, updatable = false)
    private Integer hintsRequested = 0;

    @Column(name = "completed_at")
    private Instant completedAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StepProgress() {
    }

    public StepProgress(UUID userId, UUID stepId) {
        this.userId = userId;
        this.stepId = stepId;
    }

    public void changeStatus(Status newStatus, Instant now) {
        this.status = newStatus;
        this.completedAt = newStatus == Status.COMPLETED_BY_STUDENT ? now : null;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getStepId() { return stepId; }
    public Status getStatus() { return status; }
    public Integer getHintLevel() { return hintLevel; }
    public Integer getHintsRequested() { return hintsRequested; }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
