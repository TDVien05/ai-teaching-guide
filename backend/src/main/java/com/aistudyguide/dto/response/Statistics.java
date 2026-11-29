package com.aistudyguide.dto.response;

import java.util.List;

public record Statistics(long totalAssignments, long assignmentsWithRoadmap, long totalSteps,
                         long stepsCompletedByStudent, long hintsRequested, long activeDaysLast30,
                         List<SubjectCount> bySubject, String note) {
}
