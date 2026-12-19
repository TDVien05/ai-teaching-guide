package com.aistudyguide.services.progress;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.dto.response.ProgressView;
import com.aistudyguide.entity.progress.StepProgress;
import com.aistudyguide.repo.progress.StepProgressRepository;
import com.aistudyguide.repo.roadmap.RoadmapStepRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProgressService {

    private static final Logger log = LoggerFactory.getLogger(ProgressService.class);

    private final RoadmapStepRepository steps;
    private final StepProgressRepository progress;
    private final Clock clock = Clock.systemUTC();

    public ProgressService(RoadmapStepRepository steps, StepProgressRepository progress) {
        this.steps = steps;
        this.progress = progress;
    }

    @Transactional
    public ProgressView update(UUID userId, UUID stepId, StepProgress.Status status) {
        steps.findOwned(stepId, userId).orElseThrow(ApiException::notFound);
        progress.insertIfMissing(userId, stepId); // a concurrent hint insert cannot make this save fail
        StepProgress entry = progress.findByUserIdAndStepId(userId, stepId).orElseThrow();
        entry.changeStatus(status, Instant.now(clock));
        log.info("Step progress changed: status={}", status);
        return ProgressView.from(progress.saveAndFlush(entry));
    }
}
