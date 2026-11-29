package com.aistudyguide.dto.response;

import com.aistudyguide.entity.tutoring.Message;
import java.time.Instant;
import java.util.UUID;

public record MessageView(UUID id, Message.Sender sender, String body, Message.FeedbackType feedbackType,
                          Integer hintLevel, Instant createdAt) {
    public static MessageView from(Message m) {
        return new MessageView(m.getId(), m.getSender(), m.getBody(), m.getFeedbackType(), m.getHintLevel(),
                m.getCreatedAt());
    }
}
