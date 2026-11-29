package com.aistudyguide.entity.assignment;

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

@Entity
@Table(name = "assignments")
public class Assignment {

    public enum InputType { TEXT, IMAGE, PDF }

    public enum Status { DRAFT, CONFIRMED, NEEDS_CLARIFICATION, ROADMAP_READY }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(length = 50)
    private String subject;

    @Column(nullable = false)
    private Integer grade;

    @Column(nullable = false, length = 120)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "input_type", nullable = false, length = 20)
    private InputType inputType;

    @Column(name = "draft_prompt_text", columnDefinition = "text")
    private String draftPromptText;

    @Column(name = "confirmed_prompt_text", columnDefinition = "text")
    private String confirmedPromptText;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Status status = Status.DRAFT;

    @Column(name = "idempotency_key", length = 64, updatable = false)
    private String idempotencyKey;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Assignment() {
    }

    public Assignment(UUID userId, String subject, int grade, String title, InputType inputType,
                      String draftPromptText, String idempotencyKey) {
        this.userId = userId;
        this.subject = subject;
        this.grade = grade;
        this.title = title;
        this.inputType = inputType;
        this.draftPromptText = draftPromptText;
        this.idempotencyKey = idempotencyKey;
    }

    /** The student confirms the assignment; only confirmed content is ever sent to the AI. */
    public void confirmPrompt(String promptText, Instant now) {
        this.draftPromptText = promptText;
        this.confirmedPromptText = promptText;
        this.confirmedAt = now;
        this.status = Status.CONFIRMED;
    }

    public void markRoadmapReady() {
        this.status = Status.ROADMAP_READY;
    }

    public boolean isConfirmed() {
        return confirmedPromptText != null && status != Status.DRAFT;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getSubject() { return subject; }
    public Integer getGrade() { return grade; }
    public String getTitle() { return title; }
    public InputType getInputType() { return inputType; }
    public String getDraftPromptText() { return draftPromptText; }
    public String getConfirmedPromptText() { return confirmedPromptText; }
    public Instant getConfirmedAt() { return confirmedAt; }
    public Status getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setSubject(String subject) { this.subject = subject; }
    public void setGrade(Integer grade) { this.grade = grade; }
    public void setTitle(String title) { this.title = title; }
    public void setDraftPromptText(String draftPromptText) { this.draftPromptText = draftPromptText; }
}
