package com.aistudyguide.entity.classwork;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** A student's latest submission. Rows are written by ClassSubmissionRepository.upsert. */
@Entity
@Table(name = "class_submissions")
public class ClassSubmission {

    @Id
    private UUID id;

    @Column(name = "assignment_id", nullable = false, updatable = false)
    private UUID assignmentId;

    @Column(name = "student_id", nullable = false, updatable = false)
    private UUID studentId;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    @Column(name = "submitted_at", nullable = false)
    private Instant submittedAt;

    protected ClassSubmission() {
    }

    public String getContent() { return content; }
    public Instant getSubmittedAt() { return submittedAt; }
}
