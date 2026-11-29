package com.aistudyguide.entity.roadmap;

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

/** A roadmap that passed schema and leakage checks. Only one ACTIVE roadmap per assignment. */
@Entity
@Table(name = "roadmaps")
public class Roadmap {

    public enum Status { ACTIVE, SUPERSEDED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "assignment_id", nullable = false, updatable = false)
    private UUID assignmentId;

    @Column(name = "schema_version", nullable = false, length = 10)
    private String schemaVersion;

    @Column(length = 200)
    private String topic;

    @Column(name = "learning_goal", nullable = false, length = 500)
    private String learningGoal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.ACTIVE;

    @Column(nullable = false)
    private Integer version = 1;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Roadmap() {
    }

    public Roadmap(UUID assignmentId, String schemaVersion, String topic, String learningGoal, int version) {
        this.assignmentId = assignmentId;
        this.schemaVersion = schemaVersion;
        this.topic = topic;
        this.learningGoal = learningGoal;
        this.version = version;
    }

    public UUID getId() { return id; }
    public UUID getAssignmentId() { return assignmentId; }
    public String getSchemaVersion() { return schemaVersion; }
    public String getTopic() { return topic; }
    public String getLearningGoal() { return learningGoal; }
    public Status getStatus() { return status; }
    public Integer getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
}
