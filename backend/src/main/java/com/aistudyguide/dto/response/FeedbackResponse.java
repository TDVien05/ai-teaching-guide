package com.aistudyguide.dto.response;

import com.aistudyguide.entity.analytics.FeedbackReport;
import java.time.Instant;
import java.util.UUID;

public record FeedbackResponse(UUID id, FeedbackReport.Category category, Instant createdAt, String message) {
}
