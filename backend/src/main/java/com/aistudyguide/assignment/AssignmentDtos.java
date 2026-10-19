package com.aistudyguide.assignment;

import com.aistudyguide.progress.StepProgress;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AssignmentDtos {

    public static final int MAX_PROMPT_CHARS = 8000;

    private AssignmentDtos() {
    }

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
    }

    public record ConfirmPromptRequest(
            @NotBlank(message = "Em cần nhập nội dung đề bài.")
            @Size(max = MAX_PROMPT_CHARS, message = "Đề bài tối đa 8000 ký tự.")
            String promptText,
            @Size(max = 50, message = "Tên môn quá dài.")
            String subject,
            @Min(value = 6, message = "Lớp phải từ 6 đến 9.")
            @Max(value = 9, message = "Lớp phải từ 6 đến 9.")
            Integer grade) {
    }

    public record ProgressSummary(long totalSteps, long completedSteps, long hintsRequested) {
        public static final ProgressSummary EMPTY = new ProgressSummary(0, 0, 0);
    }

    public record AssignmentSummary(UUID id, String title, String subject, Integer grade,
                                    Assignment.InputType inputType, Assignment.Status status,
                                    ProgressSummary progress, Instant createdAt, Instant updatedAt) {
    }

    public record StepView(UUID id, int order, String title, String objective, String studentAction,
                           String guidingQuestion, String selfCheck, StepProgress.Status status,
                           int hintLevel, int hintsRequested, Instant completedAt) {
    }

    public record RoadmapView(UUID id, String schemaVersion, String topic, String learningGoal, int version,
                              Instant createdAt, List<StepView> steps) {
    }

    public record AssignmentDetail(UUID id, String title, String subject, Integer grade,
                                   Assignment.InputType inputType, Assignment.Status status,
                                   String draftPromptText, String confirmedPromptText, Instant confirmedAt,
                                   Instant createdAt, Instant updatedAt, RoadmapView roadmap) {
    }

    /**
     * Màn hình xác nhận đề: {@code text} là bản nháp ghép từ các tệp đã đọc (hoặc đề gõ tay), {@code processing}
     * = còn tệp đang được đọc (client nên hỏi lại sau vài giây).
     */
    public record ExtractionView(UUID assignmentId, Assignment.InputType inputType, String text,
                                 List<String> warnings, boolean requiresConfirmation, boolean processing,
                                 List<com.aistudyguide.attachment.AttachmentDtos.AttachmentView> attachments) {
    }
}
