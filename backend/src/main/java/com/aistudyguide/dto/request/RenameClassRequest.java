package com.aistudyguide.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RenameClassRequest(
        @NotBlank(message = "Tên lớp không được để trống.")
        @Size(max = 100, message = "Tên lớp tối đa 100 ký tự.")
        String name) {
}
