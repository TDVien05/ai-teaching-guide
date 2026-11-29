package com.aistudyguide.controller.progress;

import com.aistudyguide.dto.request.UpdateProgressRequest;
import com.aistudyguide.dto.response.ProgressView;
import com.aistudyguide.security.AppUserPrincipal;
import com.aistudyguide.services.progress.ProgressService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/steps")
public class ProgressController {

    private final ProgressService service;

    public ProgressController(ProgressService service) {
        this.service = service;
    }

    @PatchMapping("/{stepId}/progress")
    public ProgressView update(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID stepId,
                               @Valid @RequestBody UpdateProgressRequest request) {
        return service.update(principal.getId(), stepId, request.status());
    }
}
