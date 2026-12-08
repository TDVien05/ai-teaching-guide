package com.aistudyguide.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SubmitClassworkRequest(
        @NotBlank(message = "Em chưa viết bài.")
        @Size(max = 20000, message = "Bài làm tối đa 20.000 ký tự.")
        String content) {

    @Override
    public String toString() {
        return "SubmitClassworkRequest[hidden]";
    }
}
