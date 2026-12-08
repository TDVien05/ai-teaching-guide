package com.aistudyguide.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateClassRequest(
        @NotBlank(message = "Tên lớp không được để trống.")
        @Size(max = 100, message = "Tên lớp tối đa 100 ký tự.")
        String name,
        @NotBlank(message = "Cần đặt mật khẩu cho lớp.")
        @Size(min = 6, max = 72, message = "Mật khẩu lớp cần từ 6 đến 72 ký tự.")
        String joinPassword) {

    @Override
    public String toString() {
        return "CreateClassRequest[hidden]";
    }
}
