package com.aistudyguide.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RoadmapView(UUID id, String schemaVersion, String topic, String learningGoal, int version,
                          Instant createdAt, List<StepView> steps) {
}
