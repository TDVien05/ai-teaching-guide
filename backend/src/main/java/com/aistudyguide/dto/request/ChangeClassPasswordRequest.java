package com.aistudyguide.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangeClassPasswordRequest(
        @NotBlank(message = "Cần đặt mật khẩu cho lớp.")
        @Size(min = 6, max = 72, message = "Mật khẩu lớp cần từ 6 đến 72 ký tự.")
        String joinPassword) {

    @Override
    public String toString() {
        return "ChangeClassPasswordRequest[hidden]";
    }
}
