package com.aistudyguide.dto.request;

import jakarta.validation.constraints.Size;

public record HistoryMessage(String role, @Size(max = 2000) String content) {
}
