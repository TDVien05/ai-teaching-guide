package com.aistudyguide.services.analytics;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.common.lib.TextNormalizer;
import com.aistudyguide.dto.request.FeedbackRequest;
import com.aistudyguide.dto.response.FeedbackResponse;
import com.aistudyguide.entity.analytics.FeedbackReport;
import com.aistudyguide.repo.analytics.FeedbackReportRepository;
import com.aistudyguide.repo.assignment.AssignmentRepository;
import com.aistudyguide.repo.roadmap.RoadmapStepRepository;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FeedbackService {

    private static final Logger log = LoggerFactory.getLogger(FeedbackService.class);

    private final FeedbackReportRepository reports;
    private final AssignmentRepository assignments;
    private final RoadmapStepRepository steps;

    public FeedbackService(FeedbackReportRepository reports, AssignmentRepository assignments,
                           RoadmapStepRepository steps) {
        this.reports = reports;
        this.assignments = assignments;
        this.steps = steps;
    }

    @Transactional
    public FeedbackResponse report(UUID userId, FeedbackRequest request) {
        if (request.assignmentId() != null) {
            assignments.findByIdAndUserId(request.assignmentId(), userId).orElseThrow(ApiException::notFound);
        }
        if (request.stepId() != null) {
            steps.findOwned(request.stepId(), userId).orElseThrow(ApiException::notFound);
        }
        FeedbackReport saved = reports.saveAndFlush(new FeedbackReport(userId, request.assignmentId(), request.stepId(),
                request.category(), TextNormalizer.normalizeOrNull(request.comment())));
        log.info("Feedback reported: category={}", saved.getCategory());
        return new FeedbackResponse(saved.getId(), saved.getCategory(), saved.getCreatedAt(),
                "Cảm ơn em đã báo cáo! Nhóm phát triển sẽ xem xét để cải thiện.");
    }
}
