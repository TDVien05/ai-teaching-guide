package com.aistudyguide.dto.response;

import java.time.Instant;
import java.util.UUID;

/** A class as its teacher sees it. The join password is never returned. */
public record TeacherClassResponse(UUID id, String name, String joinCode, long memberCount, Instant createdAt) {
}
