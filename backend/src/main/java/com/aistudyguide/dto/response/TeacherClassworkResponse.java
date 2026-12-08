package com.aistudyguide.dto.response;

import java.time.Instant;
import java.util.UUID;

public record TeacherClassworkResponse(UUID id, String title, String content, Instant dueAt, Instant createdAt,
                                       long submissionCount) {
}
