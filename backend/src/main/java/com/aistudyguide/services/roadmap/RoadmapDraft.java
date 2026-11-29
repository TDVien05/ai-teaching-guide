package com.aistudyguide.services.roadmap;

import java.util.List;

public record RoadmapDraft(String schemaVersion, String language, int grade, String subject, String topic,
                           String learningGoal, boolean needsClarification, String clarificationQuestion,
                           List<Step> steps) {
    public record Step(int order, String title, String objective, String studentAction,
                       String guidingQuestion, String selfCheck) {
    }
}
