package com.aistudyguide.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record JoinClassRequest(
        @NotBlank(message = "Em cần nhập mã lớp.")
        @Size(max = 20, message = "Mã lớp quá dài.")
        String code,
        @NotBlank(message = "Em cần nhập mật khẩu lớp.")
        @Size(max = 72, message = "Mật khẩu lớp quá dài.")
        String password) {

    @Override
    public String toString() {
        return "JoinClassRequest[hidden]";
    }
}
