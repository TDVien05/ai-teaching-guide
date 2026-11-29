package com.aistudyguide.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConfirmPromptRequest(
        @NotBlank(message = "Em cần nhập nội dung đề bài.")
        @Size(max = CreateAssignmentRequest.MAX_PROMPT_CHARS, message = "Đề bài tối đa 8000 ký tự.")
        String promptText,
        @Size(max = 50, message = "Tên môn quá dài.")
        String subject,
        @Min(value = 6, message = "Lớp phải từ 6 đến 9.")
        @Max(value = 9, message = "Lớp phải từ 6 đến 9.")
        Integer grade) {
}
