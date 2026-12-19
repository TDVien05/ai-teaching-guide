package com.aistudyguide.entity.classwork;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

/** Work a teacher hands out to one class. Not the student's own {@code Assignment} for the AI tutor. */
@Entity
@Table(name = "class_assignments")
public class ClassAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "class_id", nullable = false, updatable = false)
    private UUID classId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    /** Null means there is no deadline. */
    @Column(name = "due_at")
    private Instant dueAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ClassAssignment() {
    }

    public ClassAssignment(UUID classId, String title, String content, Instant dueAt) {
        this.classId = classId;
        this.title = title;
        this.content = content;
        this.dueAt = dueAt;
    }

    public void update(String title, String content, Instant dueAt) {
        this.title = title;
        this.content = content;
        this.dueAt = dueAt;
    }

    public boolean closedAt(Instant now) {
        return dueAt != null && now.isAfter(dueAt);
    }

    public UUID getId() { return id; }
    public UUID getClassId() { return classId; }
    public String getTitle() { return title; }
    public String getContent() { return content; }
    public Instant getDueAt() { return dueAt; }
    public Instant getCreatedAt() { return createdAt; }
}
