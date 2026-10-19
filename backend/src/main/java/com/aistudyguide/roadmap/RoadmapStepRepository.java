package com.aistudyguide.roadmap;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RoadmapStepRepository extends JpaRepository<RoadmapStep, UUID> {

    List<RoadmapStep> findByRoadmapIdOrderBySortOrder(UUID roadmapId);

    /** Ownership check cho mọi endpoint {@code /steps/{stepId}/...}: bước phải thuộc bài của chính user. */
    @Query("""
            select s from RoadmapStep s, Roadmap r, com.aistudyguide.assignment.Assignment a
            where s.id = :stepId and s.roadmapId = r.id and r.assignmentId = a.id and a.userId = :userId
            """)
    Optional<RoadmapStep> findOwned(UUID stepId, UUID userId);
}
