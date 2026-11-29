package com.aistudyguide.dto.response;

import com.aistudyguide.entity.assignment.Assignment;
import java.time.Instant;
import java.util.UUID;

public record AssignmentSummary(UUID id, String title, String subject, Integer grade,
                                Assignment.InputType inputType, Assignment.Status status,
                                ProgressSummary progress, Instant createdAt, Instant updatedAt) {
}
