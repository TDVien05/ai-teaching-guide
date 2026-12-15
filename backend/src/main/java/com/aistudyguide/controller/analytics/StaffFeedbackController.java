package com.aistudyguide.controller.analytics;

import com.aistudyguide.dto.request.StaffFeedbackRequest;
import com.aistudyguide.dto.response.FeedbackResponse;
import com.aistudyguide.dto.response.StaffFeedbackView;
import com.aistudyguide.security.AppUserPrincipal;
import com.aistudyguide.services.analytics.FeedbackService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Feedback about the system: teachers write it, admins read it (roles are enforced by path in SecurityConfig). */
@RestController
@RequestMapping("/api/v1")
public class StaffFeedbackController {

    private final FeedbackService service;

    public StaffFeedbackController(FeedbackService service) {
        this.service = service;
    }

    @PostMapping("/teacher/feedback")
    @ResponseStatus(HttpStatus.CREATED)
    public FeedbackResponse send(@AuthenticationPrincipal AppUserPrincipal principal,
                                 @Valid @RequestBody StaffFeedbackRequest request) {
        return service.reportSystem(principal.getId(), request);
    }

    @GetMapping("/admin/feedback")
    public List<StaffFeedbackView> fromTeachers() {
        return service.fromTeachers();
    }
}
