package com.aistudyguide.repo.progress;

import com.aistudyguide.entity.progress.StepProgress;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface StepProgressRepository extends JpaRepository<StepProgress, UUID> {

    Optional<StepProgress> findByUserIdAndStepId(UUID userId, UUID stepId);

    List<StepProgress> findByUserIdAndStepIdIn(UUID userId, Collection<UUID> stepIds);

    /** Native SQL skips {@code @UpdateTimestamp}, so {@code updated_at} is set here. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            insert into step_progress (user_id, step_id, status, hint_level, hints_requested)
            values (:userId, :stepId, 'NOT_STARTED', :level, 1)
            on conflict (user_id, step_id)
            do update set hint_level = greatest(step_progress.hint_level, :level),
                hints_requested = step_progress.hints_requested + 1, updated_at = now()
            """, nativeQuery = true)
    void recordHint(UUID userId, UUID stepId, int level);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            insert into step_progress (user_id, step_id, status) values (:userId, :stepId, 'NOT_STARTED')
            on conflict (user_id, step_id) do nothing
            """, nativeQuery = true)
    void insertIfMissing(UUID userId, UUID stepId);
}
