package com.aistudyguide.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public record CreateClassworkRequest(
        @NotBlank(message = "Tên bài tập không được để trống.")
        @Size(max = 200, message = "Tên bài tập tối đa 200 ký tự.")
        String title,
        @NotBlank(message = "Đề bài không được để trống.")
        @Size(max = 20000, message = "Đề bài tối đa 20.000 ký tự.")
        String content,
        Instant dueAt) {

    @Override
    public String toString() {
        return "CreateClassworkRequest[hidden]";
    }
}
