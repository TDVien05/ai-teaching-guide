package com.aistudyguide.dto.request;

import com.aistudyguide.entity.analytics.FeedbackReport;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record FeedbackRequest(
        @NotNull(message = "Em hãy chọn loại báo cáo.") FeedbackReport.Category category,
        UUID assignmentId,
        UUID stepId,
        @Size(max = 1000, message = "Nội dung tối đa 1000 ký tự.") String comment) {
}
