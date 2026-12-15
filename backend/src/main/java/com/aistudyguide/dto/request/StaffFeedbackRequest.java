package com.aistudyguide.dto.request;

import com.aistudyguide.entity.analytics.FeedbackReport;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Feedback about the system from a teacher. Only {@code BUG} and {@code OTHER} are accepted. */
public record StaffFeedbackRequest(
        @NotNull(message = "Thầy/cô hãy chọn loại góp ý.") FeedbackReport.Category category,
        @NotBlank(message = "Thầy/cô hãy nhập nội dung góp ý.")
        @Size(max = 1000, message = "Nội dung tối đa 1000 ký tự.") String comment) {
}
