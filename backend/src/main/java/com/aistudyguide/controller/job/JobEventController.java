package com.aistudyguide.controller.job;

import com.aistudyguide.common.event.JobEventHub;
import com.aistudyguide.security.AppUserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/jobs")
public class JobEventController {
    private final JobEventHub events;
    public JobEventController(JobEventHub events) { this.events = events; }

    @GetMapping(value = "/events", produces = "text/event-stream")
    public SseEmitter events(@AuthenticationPrincipal AppUserPrincipal principal) {
        return events.subscribe(principal.getId());
    }
}
