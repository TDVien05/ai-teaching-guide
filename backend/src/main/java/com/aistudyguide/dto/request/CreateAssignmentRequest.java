package com.aistudyguide.dto.request;

import com.aistudyguide.entity.assignment.Assignment;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateAssignmentRequest(
        @NotNull(message = "Em hãy chọn lớp.")
        @Min(value = 6, message = "Lớp phải từ 6 đến 9.")
        @Max(value = 9, message = "Lớp phải từ 6 đến 9.")
        Integer grade,
        @Size(max = 50, message = "Tên môn quá dài.")
        String subject,
        @Size(max = 120, message = "Tiêu đề tối đa 120 ký tự.")
        String title,
        @NotNull(message = "Em hãy chọn cách nhập đề.")
        Assignment.InputType inputType,
        @Size(max = MAX_PROMPT_CHARS, message = "Đề bài tối đa 8000 ký tự.")
        String promptText) {

    public static final int MAX_PROMPT_CHARS = 8000;
}
