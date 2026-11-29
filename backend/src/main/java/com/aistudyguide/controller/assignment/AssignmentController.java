package com.aistudyguide.controller.assignment;

import com.aistudyguide.dto.request.ConfirmPromptRequest;
import com.aistudyguide.dto.request.CreateAssignmentRequest;
import com.aistudyguide.dto.response.AssignmentDetail;
import com.aistudyguide.dto.response.AssignmentSummary;
import com.aistudyguide.dto.response.ExtractionView;
import com.aistudyguide.dto.response.PageResponse;
import com.aistudyguide.security.AppUserPrincipal;
import com.aistudyguide.services.assignment.AssignmentService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/assignments")
public class AssignmentController {

    private final AssignmentService service;

    public AssignmentController(AssignmentService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<AssignmentDetail> create(@AuthenticationPrincipal AppUserPrincipal principal,
                                                   @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
                                                   @Valid @RequestBody CreateAssignmentRequest request) {
        AssignmentService.CreateResult result = service.create(principal.getId(), request, idempotencyKey);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.assignment());
    }

    @GetMapping
    public PageResponse<AssignmentSummary> list(@AuthenticationPrincipal AppUserPrincipal principal,
                                                @RequestParam(required = false) String subject,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return service.list(principal.getId(), subject, page, size);
    }

    @GetMapping("/{id}")
    public AssignmentDetail get(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID id) {
        return service.get(principal.getId(), id);
    }

    @GetMapping("/{id}/extraction")
    public ExtractionView extraction(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID id) {
        return service.extraction(principal.getId(), id);
    }

    @PatchMapping("/{id}/prompt")
    public AssignmentDetail confirmPrompt(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID id,
                                          @Valid @RequestBody ConfirmPromptRequest request) {
        return service.confirmPrompt(principal.getId(), id, request);
    }

    @PostMapping("/{id}/roadmap")
    public AssignmentDetail createRoadmap(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID id) {
        return service.requestRoadmap(principal.getId(), id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID id) {
        service.delete(principal.getId(), id);
        return ResponseEntity.noContent().build();
    }
}
