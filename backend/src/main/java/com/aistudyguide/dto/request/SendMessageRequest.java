package com.aistudyguide.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SendMessageRequest(
        @NotBlank(message = "Em hãy nhập nội dung tin nhắn.")
        @Size(max = 2000, message = "Tin nhắn tối đa 2000 ký tự.")
        String message,
        boolean requestHint) {
}
