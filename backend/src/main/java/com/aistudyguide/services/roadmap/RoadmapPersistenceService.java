package com.aistudyguide.services.roadmap;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.entity.assignment.Assignment;
import com.aistudyguide.entity.roadmap.Roadmap;
import com.aistudyguide.entity.roadmap.RoadmapStep;
import com.aistudyguide.repo.assignment.AssignmentRepository;
import com.aistudyguide.repo.roadmap.RoadmapRepository;
import com.aistudyguide.repo.roadmap.RoadmapStepRepository;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoadmapPersistenceService {

    private static final Logger log = LoggerFactory.getLogger(RoadmapPersistenceService.class);
    private final AssignmentRepository assignments;
    private final RoadmapRepository roadmaps;
    private final RoadmapStepRepository steps;

    public RoadmapPersistenceService(AssignmentRepository assignments, RoadmapRepository roadmaps,
                                     RoadmapStepRepository steps) {
        this.assignments = assignments;
        this.roadmaps = roadmaps;
        this.steps = steps;
    }

    @Transactional
    public void save(UUID userId, UUID assignmentId, RoadmapDraft draft) {
        Assignment assignment = assignments.findByIdAndUserId(assignmentId, userId)
                .orElseThrow(ApiException::notFound);
        if (!assignment.isConfirmed()) {
            throw ApiException.conflict("INPUT_NEEDS_CONFIRMATION", "Em hãy xác nhận đề bài trước khi tạo lộ trình nhé.");
        }
        if (roadmaps.findByAssignmentIdAndStatus(assignmentId, Roadmap.Status.ACTIVE).isPresent()) return;

        Roadmap roadmap = roadmaps.saveAndFlush(new Roadmap(assignmentId, draft.schemaVersion(), draft.topic(),
                draft.learningGoal(), 1));
        List<RoadmapStep> roadmapSteps = draft.steps().stream()
                .map(step -> new RoadmapStep(roadmap.getId(), step.order(), step.title(), step.objective(),
                        step.studentAction(), step.guidingQuestion(), step.selfCheck()))
                .toList();
        steps.saveAll(roadmapSteps);
        assignment.markRoadmapReady();
        assignments.save(assignment);
        log.info("Roadmap saved: steps={}", roadmapSteps.size());
    }
}
