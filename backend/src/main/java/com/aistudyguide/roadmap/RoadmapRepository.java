package com.aistudyguide.roadmap;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoadmapRepository extends JpaRepository<Roadmap, UUID> {

    Optional<Roadmap> findByAssignmentIdAndStatus(UUID assignmentId, Roadmap.Status status);
}
