package com.aistudyguide.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @Size(min = 1, max = 50, message = "Bút danh cần từ 1 đến 50 ký tự.")
        String displayName,
        @Min(value = 6, message = "Lớp phải từ 6 đến 9.")
        @Max(value = 9, message = "Lớp phải từ 6 đến 9.")
        Integer grade) {
}
