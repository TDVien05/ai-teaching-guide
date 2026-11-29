package com.aistudyguide.dto.response;

public record ProgressSummary(long totalSteps, long completedSteps, long hintsRequested) {
    public static final ProgressSummary EMPTY = new ProgressSummary(0, 0, 0);
}
