package com.aistudyguide.dto.response;

import com.aistudyguide.entity.progress.StepProgress;
import java.time.Instant;
import java.util.UUID;

public record StepView(UUID id, int order, String title, String objective, String studentAction,
                       String guidingQuestion, String selfCheck, StepProgress.Status status,
                       int hintLevel, int hintsRequested, Instant completedAt) {
}
