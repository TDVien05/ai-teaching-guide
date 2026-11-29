package com.aistudyguide.services.progress;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.dto.response.ProgressView;
import com.aistudyguide.entity.progress.StepProgress;
import com.aistudyguide.repo.progress.StepProgressRepository;
import com.aistudyguide.repo.roadmap.RoadmapStepRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProgressService {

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
        StepProgress entry = progress.findByUserIdAndStepId(userId, stepId)
                .orElseGet(() -> new StepProgress(userId, stepId));
        entry.changeStatus(status, Instant.now(clock));
        return ProgressView.from(progress.saveAndFlush(entry));
    }
}
