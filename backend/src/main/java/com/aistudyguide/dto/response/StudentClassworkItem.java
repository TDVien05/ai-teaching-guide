package com.aistudyguide.dto.response;

import java.time.Instant;
import java.util.UUID;

/** One line of the student's list. {@code submittedAt} is null until the student submits. */
public record StudentClassworkItem(UUID id, String title, String className, Instant dueAt, Instant createdAt,
                                   Instant submittedAt) {
}
