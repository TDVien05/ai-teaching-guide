package com.aistudyguide.controller.analytics;

import com.aistudyguide.dto.request.FeedbackRequest;
import com.aistudyguide.dto.response.FeedbackResponse;
import com.aistudyguide.security.AppUserPrincipal;
import com.aistudyguide.services.analytics.FeedbackService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/feedback")
public class FeedbackController {

    private final FeedbackService service;

    public FeedbackController(FeedbackService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FeedbackResponse report(@AuthenticationPrincipal AppUserPrincipal principal,
                                   @Valid @RequestBody FeedbackRequest request) {
        return service.report(principal.getId(), request);
    }
}
