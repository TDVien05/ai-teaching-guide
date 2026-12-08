package com.aistudyguide.dto.response;

import java.time.Instant;
import java.util.UUID;

/** One piece of work with the student's own submission; the two submission fields are null before submitting. */
public record StudentClassworkResponse(UUID id, String title, String className, String content, Instant dueAt,
                                       String submission, Instant submittedAt) {
}
