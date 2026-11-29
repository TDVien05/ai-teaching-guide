package com.aistudyguide.dto.response;

import com.aistudyguide.entity.assignment.Assignment;
import java.time.Instant;
import java.util.UUID;

public record AssignmentDetail(UUID id, String title, String subject, Integer grade,
                               Assignment.InputType inputType, Assignment.Status status,
                               String draftPromptText, String confirmedPromptText, Instant confirmedAt,
                               Instant createdAt, Instant updatedAt, RoadmapView roadmap) {
}
