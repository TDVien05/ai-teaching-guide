package com.aistudyguide.entity.analytics;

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

/**
 * Reports, especially students' "the AI gave away the answer": input for improving guardrails (PROJECT.md §9). A
 * teacher's feedback about the system is stored here too ({@code BUG} or {@code OTHER}, no assignment or step).
 */
@Entity
@Table(name = "feedback_reports")
public class FeedbackReport {

    public enum Category { ANSWER_LEAK, WRONG_CONTENT, SAFETY, BUG, OTHER }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "assignment_id", updatable = false)
    private UUID assignmentId;

    @Column(name = "step_id", updatable = false)
    private UUID stepId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Category category;

    @Column(length = 1000)
    private String comment;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected FeedbackReport() {
    }

    public FeedbackReport(UUID userId, UUID assignmentId, UUID stepId, Category category, String comment) {
        this.userId = userId;
        this.assignmentId = assignmentId;
        this.stepId = stepId;
        this.category = category;
        this.comment = comment;
    }

    public UUID getId() { return id; }
    public Category getCategory() { return category; }
    public Instant getCreatedAt() { return createdAt; }
}
