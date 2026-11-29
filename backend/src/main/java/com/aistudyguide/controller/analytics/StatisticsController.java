package com.aistudyguide.controller.analytics;

import com.aistudyguide.dto.response.Statistics;
import com.aistudyguide.security.AppUserPrincipal;
import com.aistudyguide.services.analytics.StatisticsService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/statistics")
public class StatisticsController {

    private final StatisticsService service;

    public StatisticsController(StatisticsService service) {
        this.service = service;
    }

    @GetMapping
    public Statistics statistics(@AuthenticationPrincipal AppUserPrincipal principal) {
        return service.statistics(principal.getId());
    }
}
