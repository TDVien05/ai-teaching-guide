package com.aistudyguide.dto.response;

import java.time.Instant;

public record Reply(String body, Instant createdAt) {
}
