package com.aistudyguide.services.analytics;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.common.lib.TextNormalizer;
import com.aistudyguide.dto.request.FeedbackRequest;
import com.aistudyguide.dto.request.StaffFeedbackRequest;
import com.aistudyguide.dto.response.FeedbackResponse;
import com.aistudyguide.dto.response.StaffFeedbackView;
import com.aistudyguide.entity.analytics.FeedbackReport;
import com.aistudyguide.repo.analytics.FeedbackReportRepository;
import com.aistudyguide.repo.assignment.AssignmentRepository;
import com.aistudyguide.repo.roadmap.RoadmapStepRepository;
import com.aistudyguide.entity.auth.User;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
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

    /** shortcut: the admin list is the newest 200, no paging; add paging when there are more reports than that. */
    private static final int STAFF_LIST_LIMIT = 200;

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

    /** Feedback about the system from a teacher. Only {@code BUG} and {@code OTHER} fit; the text is never logged. */
    @Transactional
    public FeedbackResponse reportSystem(UUID teacherId, StaffFeedbackRequest request) {
        FeedbackReport.Category category = request.category();
        if (category != FeedbackReport.Category.BUG && category != FeedbackReport.Category.OTHER) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Loại góp ý không hợp lệ.");
        }
        FeedbackReport saved = reports.saveAndFlush(new FeedbackReport(teacherId, null, null, category,
                TextNormalizer.normalizeOrNull(request.comment())));
        log.info("System feedback reported: category={}", saved.getCategory());
        return new FeedbackResponse(saved.getId(), saved.getCategory(), saved.getCreatedAt(),
                "Cảm ơn thầy/cô đã góp ý! Nhóm phát triển sẽ xem xét để cải thiện.");
    }

    @Transactional(readOnly = true)
    public List<StaffFeedbackView> fromTeachers() {
        return reports.findFromRole(User.Role.TEACHER, PageRequest.of(0, STAFF_LIST_LIMIT));
    }
}
