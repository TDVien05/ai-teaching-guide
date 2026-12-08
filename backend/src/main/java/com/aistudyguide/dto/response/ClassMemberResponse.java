package com.aistudyguide.dto.response;

import java.time.Instant;
import java.util.UUID;

/**
 * Everything a teacher may see about a member (PROJECT.md §1, 2026-12-08). {@code id} identifies the membership, not
 * the student's account, and only serves to remove it. Do not add fields without approval.
 */
public record ClassMemberResponse(UUID id, String displayName, Instant joinedAt) {
}
