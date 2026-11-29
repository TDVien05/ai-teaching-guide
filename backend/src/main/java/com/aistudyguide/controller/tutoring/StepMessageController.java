package com.aistudyguide.controller.tutoring;

import com.aistudyguide.dto.request.SendMessageRequest;
import com.aistudyguide.dto.response.JobAccepted;
import com.aistudyguide.dto.response.MessageView;
import com.aistudyguide.dto.response.PageResponse;
import com.aistudyguide.security.AppUserPrincipal;
import com.aistudyguide.services.tutoring.StepMessageService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Chat about a single assignment step. */
@RestController
@RequestMapping("/api/v1/steps")
public class StepMessageController {

    private final StepMessageService service;

    public StepMessageController(StepMessageService service) {
        this.service = service;
    }

    @GetMapping("/{stepId}/messages")
    public PageResponse<MessageView> history(@AuthenticationPrincipal AppUserPrincipal principal,
                                             @PathVariable UUID stepId,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "50") int size) {
        return service.history(principal.getId(), stepId, page, size);
    }

    @PostMapping("/{stepId}/messages")
    public ResponseEntity<JobAccepted> send(@AuthenticationPrincipal AppUserPrincipal principal,
                                            @PathVariable UUID stepId,
                                            @Valid @RequestBody SendMessageRequest request) {
        return ResponseEntity.accepted().body(new JobAccepted(service.send(principal.getId(), stepId, request)));
    }
}
