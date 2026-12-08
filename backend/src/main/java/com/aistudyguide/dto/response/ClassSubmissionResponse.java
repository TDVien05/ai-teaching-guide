package com.aistudyguide.dto.response;

import java.time.Instant;

/** A member's submission as the teacher sees it. Do not add fields about the student without approval. */
public record ClassSubmissionResponse(String displayName, String content, Instant submittedAt) {
}
