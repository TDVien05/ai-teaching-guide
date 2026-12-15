package com.aistudyguide.dto.response;

import java.time.Instant;
import java.util.UUID;

/**
 * One current member of a class and their submission to one assignment, as the teacher sees it (PROJECT.md §1,
 * 2026-12-08). {@code memberId} identifies the membership, not the student's account. {@code submittedAt} and
 * {@code content} are null until the member submits. Do not add fields about the student without approval.
 */
public record SubmissionStatusResponse(UUID memberId, String displayName, Instant joinedAt, Instant submittedAt,
                                       String content) {
}
