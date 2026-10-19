package com.aistudyguide.analytics;

import com.aistudyguide.assignment.AssignmentRepository;
import com.aistudyguide.common.ApiException;
import com.aistudyguide.common.TextNormalizer;
import com.aistudyguide.roadmap.RoadmapStepRepository;
import com.aistudyguide.security.AppUserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/feedback")
public class FeedbackController {

    public record FeedbackRequest(
            @NotNull(message = "Em hãy chọn loại báo cáo.") FeedbackReport.Category category,
            UUID assignmentId,
            UUID stepId,
            @Size(max = 1000, message = "Nội dung tối đa 1000 ký tự.") String comment) {
    }

    public record FeedbackResponse(UUID id, FeedbackReport.Category category, Instant createdAt, String message) {
    }

    private final FeedbackReportRepository reports;
    private final AssignmentRepository assignments;
    private final RoadmapStepRepository steps;

    public FeedbackController(FeedbackReportRepository reports, AssignmentRepository assignments,
                              RoadmapStepRepository steps) {
        this.reports = reports;
        this.assignments = assignments;
        this.steps = steps;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public FeedbackResponse report(@AuthenticationPrincipal AppUserPrincipal principal,
                                   @Valid @RequestBody FeedbackRequest request) {
        UUID userId = principal.getId();
        if (request.assignmentId() != null) {
            assignments.findByIdAndUserId(request.assignmentId(), userId).orElseThrow(ApiException::notFound);
        }
        if (request.stepId() != null) {
            steps.findOwned(request.stepId(), userId).orElseThrow(ApiException::notFound);
        }
        FeedbackReport saved = reports.saveAndFlush(new FeedbackReport(userId, request.assignmentId(), request.stepId(),
                request.category(), TextNormalizer.normalizeOrNull(request.comment())));
        return new FeedbackResponse(saved.getId(), saved.getCategory(), saved.getCreatedAt(),
                "Cảm ơn em đã báo cáo! Nhóm phát triển sẽ xem xét để cải thiện.");
    }
}
