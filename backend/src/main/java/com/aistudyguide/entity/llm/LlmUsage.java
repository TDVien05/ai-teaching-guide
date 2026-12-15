package com.aistudyguide.entity.llm;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

/** Metadata of one LLM call, used for quotas and cost tracking. Contains no prompt or completion content. */
@Entity
@Table(name = "llm_usage")
public class LlmUsage {

    public enum Task { ROADMAP, GUIDE_STEP, GENERAL_CHAT, EXTRACTION, EMBEDDING,
        /** No longer written; old rows may still hold it. */
        KNOWLEDGE }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "assignment_id")
    private UUID assignmentId;

    @Column(nullable = false, length = 20)
    private String task;

    @Column(nullable = false, length = 120)
    private String model;

    @Column(nullable = false, length = 30)
    private String outcome;

    @Column(name = "input_tokens")
    private Integer inputTokens;

    @Column(name = "output_tokens")
    private Integer outputTokens;

    @Column(name = "latency_ms")
    private Integer latencyMs;

    @Column(name = "estimated_cost", precision = 12, scale = 6)
    private BigDecimal estimatedCost;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LlmUsage() {
    }

    public LlmUsage(UUID userId, UUID assignmentId, Task task, String model, String outcome, Integer inputTokens,
                    Integer outputTokens, Integer latencyMs, BigDecimal estimatedCost) {
        this.userId = userId;
        this.assignmentId = assignmentId;
        this.task = task.name();
        this.model = model;
        this.outcome = outcome;
        this.inputTokens = inputTokens;
        this.outputTokens = outputTokens;
        this.latencyMs = latencyMs;
        this.estimatedCost = estimatedCost;
    }

    public UUID getId() { return id; }
    public String getTask() { return task; }
    public String getModel() { return model; }
    public String getOutcome() { return outcome; }
    public Integer getInputTokens() { return inputTokens; }
    public Integer getOutputTokens() { return outputTokens; }
}
