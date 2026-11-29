package com.aistudyguide.controller.tutoring;

import com.aistudyguide.dto.request.SendRequest;
import com.aistudyguide.dto.response.JobAccepted;
import com.aistudyguide.security.AppUserPrincipal;
import com.aistudyguide.services.tutoring.GeneralChatService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** A stateless tutoring endpoint for questions that are not attached to an assignment. */
@RestController
@RequestMapping("/api/v1/chat")
public class GeneralChatController {

    private final GeneralChatService service;

    public GeneralChatController(GeneralChatService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<JobAccepted> send(@AuthenticationPrincipal AppUserPrincipal principal,
                                            @Valid @RequestBody SendRequest request) {
        return ResponseEntity.accepted().body(new JobAccepted(service.submit(principal.getId(), request)));
    }
}
