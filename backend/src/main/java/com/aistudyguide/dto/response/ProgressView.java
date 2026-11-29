package com.aistudyguide.dto.response;

import com.aistudyguide.entity.progress.StepProgress;
import java.time.Instant;
import java.util.UUID;

public record ProgressView(UUID stepId, StepProgress.Status status, int hintLevel, int hintsRequested,
                           Instant completedAt, boolean selfReported) {
    public static ProgressView from(StepProgress p) {
        // selfReported is always true: the status is marked by the student, not verified by the AI.
        return new ProgressView(p.getStepId(), p.getStatus(), p.getHintLevel(), p.getHintsRequested(),
                p.getCompletedAt(), true);
    }
}
