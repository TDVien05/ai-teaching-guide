package com.aistudyguide.dto.request;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank(message = "Em cần nhập tên đăng nhập.") String username,
        @NotBlank(message = "Em cần nhập mật khẩu.") String password) {
}
