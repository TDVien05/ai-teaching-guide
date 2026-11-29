package com.aistudyguide.dto.request;

import com.aistudyguide.entity.progress.StepProgress;
import jakarta.validation.constraints.NotNull;

public record UpdateProgressRequest(@NotNull(message = "Em hãy chọn trạng thái.") StepProgress.Status status) {
}
