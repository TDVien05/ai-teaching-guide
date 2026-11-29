package com.aistudyguide.entity.tutoring;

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

/** A message in a tutoring session. Only validated AI replies are stored; retention applies (docs/data-retention.md). */
@Entity
@Table(name = "messages")
public class Message {

    public enum Sender { STUDENT, TUTOR, SYSTEM }

    public enum FeedbackType { QUESTION, HINT, FEEDBACK, CLARIFY, SAFETY }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "conversation_id", nullable = false, updatable = false)
    private UUID conversationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Sender sender;

    @Column(nullable = false, length = 4000)
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(name = "feedback_type", length = 20)
    private FeedbackType feedbackType;

    @Column(name = "hint_level")
    private Integer hintLevel;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Message() {
    }

    public Message(UUID conversationId, Sender sender, String body, FeedbackType feedbackType, Integer hintLevel) {
        this.conversationId = conversationId;
        this.sender = sender;
        this.body = body;
        this.feedbackType = feedbackType;
        this.hintLevel = hintLevel;
    }

    public UUID getId() { return id; }
    public UUID getConversationId() { return conversationId; }
    public Sender getSender() { return sender; }
    public String getBody() { return body; }
    public FeedbackType getFeedbackType() { return feedbackType; }
    public Integer getHintLevel() { return hintLevel; }
    public Instant getCreatedAt() { return createdAt; }
}
