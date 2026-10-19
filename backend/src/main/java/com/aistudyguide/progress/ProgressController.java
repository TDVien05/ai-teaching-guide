package com.aistudyguide.progress;

import com.aistudyguide.common.ApiException;
import com.aistudyguide.roadmap.RoadmapStepRepository;
import com.aistudyguide.security.AppUserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/steps")
public class ProgressController {

    public record UpdateProgressRequest(@NotNull(message = "Em hãy chọn trạng thái.") StepProgress.Status status) {
    }

    public record ProgressView(UUID stepId, StepProgress.Status status, int hintLevel, int hintsRequested,
                               Instant completedAt, boolean selfReported) {
        static ProgressView from(StepProgress p) {
            // selfReported luôn true: trạng thái do học sinh tự đánh dấu, không phải AI xác minh.
            return new ProgressView(p.getStepId(), p.getStatus(), p.getHintLevel(), p.getHintsRequested(),
                    p.getCompletedAt(), true);
        }
    }

    private final RoadmapStepRepository steps;
    private final StepProgressRepository progress;
    private final Clock clock = Clock.systemUTC();

    public ProgressController(RoadmapStepRepository steps, StepProgressRepository progress) {
        this.steps = steps;
        this.progress = progress;
    }

    @PatchMapping("/{stepId}/progress")
    @Transactional
    public ProgressView update(@AuthenticationPrincipal AppUserPrincipal principal, @PathVariable UUID stepId,
                               @Valid @RequestBody UpdateProgressRequest request) {
        steps.findOwned(stepId, principal.getId()).orElseThrow(ApiException::notFound);
        StepProgress entry = progress.findByUserIdAndStepId(principal.getId(), stepId)
                .orElseGet(() -> new StepProgress(principal.getId(), stepId));
        entry.changeStatus(request.status(), Instant.now(clock));
        return ProgressView.from(progress.saveAndFlush(entry));
    }
}
