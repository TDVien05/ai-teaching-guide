package com.aistudyguide.dto.request;

import jakarta.validation.constraints.NotBlank;

public record DeleteAccountRequest(
        @NotBlank(message = "Em cần nhập mật khẩu để xác nhận.") String password) {
}
