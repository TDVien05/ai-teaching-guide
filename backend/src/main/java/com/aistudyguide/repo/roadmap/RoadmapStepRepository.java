package com.aistudyguide.repo.roadmap;

import com.aistudyguide.entity.roadmap.RoadmapStep;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RoadmapStepRepository extends JpaRepository<RoadmapStep, UUID> {

    List<RoadmapStep> findByRoadmapIdOrderBySortOrder(UUID roadmapId);

    /** Ownership check for every {@code /steps/{stepId}/...} endpoint: the step must belong to the user's own assignment. */
    @Query("""
            select s from RoadmapStep s, Roadmap r, Assignment a
            where s.id = :stepId and s.roadmapId = r.id and r.assignmentId = a.id and a.userId = :userId
            """)
    Optional<RoadmapStep> findOwned(UUID stepId, UUID userId);
}
