package com.aistudyguide.repo.progress;

import com.aistudyguide.entity.progress.StepProgress;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StepProgressRepository extends JpaRepository<StepProgress, UUID> {

    Optional<StepProgress> findByUserIdAndStepId(UUID userId, UUID stepId);

    List<StepProgress> findByUserIdAndStepIdIn(UUID userId, Collection<UUID> stepIds);
}
