package com.aistudyguide.dto.response;

import java.time.Instant;
import java.util.UUID;

/** A class as a member sees it: no join code and no other members. */
public record JoinedClassResponse(UUID id, String name, String teacherName, Instant joinedAt) {
}
