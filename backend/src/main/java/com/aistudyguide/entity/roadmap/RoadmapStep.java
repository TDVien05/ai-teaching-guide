package com.aistudyguide.entity.roadmap;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "roadmap_steps")
public class RoadmapStep {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "roadmap_id", nullable = false, updatable = false)
    private UUID roadmapId;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, length = 500)
    private String objective;

    @Column(name = "student_action", nullable = false, length = 1000)
    private String studentAction;

    @Column(name = "guiding_question", nullable = false, length = 500)
    private String guidingQuestion;

    @Column(name = "self_check", nullable = false, length = 500)
    private String selfCheck;

    protected RoadmapStep() {
    }

    public RoadmapStep(UUID roadmapId, int sortOrder, String title, String objective, String studentAction,
                       String guidingQuestion, String selfCheck) {
        this.roadmapId = roadmapId;
        this.sortOrder = sortOrder;
        this.title = title;
        this.objective = objective;
        this.studentAction = studentAction;
        this.guidingQuestion = guidingQuestion;
        this.selfCheck = selfCheck;
    }

    public UUID getId() { return id; }
    public UUID getRoadmapId() { return roadmapId; }
    public Integer getSortOrder() { return sortOrder; }
    public String getTitle() { return title; }
    public String getObjective() { return objective; }
    public String getStudentAction() { return studentAction; }
    public String getGuidingQuestion() { return guidingQuestion; }
    public String getSelfCheck() { return selfCheck; }
}
