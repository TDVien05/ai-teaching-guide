package com.aistudyguide.controller.progress;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aistudyguide.IntegrationTestBase;
import com.aistudyguide.entity.roadmap.Roadmap;
import com.aistudyguide.entity.roadmap.RoadmapStep;
import com.aistudyguide.repo.roadmap.RoadmapRepository;
import com.aistudyguide.repo.roadmap.RoadmapStepRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;

/**
 * Roadmaps are only created by the LLM (Phase 2), so this test inserts a sample roadmap directly into the DB to check
 * progress, ownership and statistics. It is a test fixture, not data shown in the app.
 */
class ProgressAndStatisticsIT extends IntegrationTestBase {

    @Autowired
    RoadmapRepository roadmaps;

    @Autowired
    RoadmapStepRepository steps;

    private List<RoadmapStep> seedRoadmap(UUID assignmentId) {
        Roadmap roadmap = roadmaps.saveAndFlush(new Roadmap(assignmentId, "1.0", "Cảm nhận ca dao",
                "Biết nhận diện dữ kiện và chọn cách biểu diễn quan hệ", 1));
        return steps.saveAllAndFlush(List.of(
                new RoadmapStep(roadmap.getId(), 1, "Đọc và tóm tắt đề", "Xác định dữ kiện",
                        "Viết lại dữ kiện bằng lời của em", "Đề đã cho những đại lượng nào?",
                        "Em đã phân biệt dữ kiện và yêu cầu chưa?"),
                new RoadmapStep(roadmap.getId(), 2, "Chọn mối quan hệ", "Kết nối kiến thức",
                        "Xác định quan hệ tổng quát", "Đại lượng nào phụ thuộc đại lượng nào?",
                        "Quan hệ em chọn có đúng loại đại lượng không?")));
    }

    @Test
    void studentMarksOwnStepsAndStatisticsReflectSelfReportedProgress() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("prog"));
        UUID assignmentId = createTextAssignment(session, "Đề bài mẫu cho kiểm thử tiến độ.");
        List<RoadmapStep> seeded = seedRoadmap(assignmentId);
        UUID step1 = seeded.get(0).getId();

        mvc.perform(get("/api/v1/assignments/{id}", assignmentId).session(session))
                .andExpect(jsonPath("$.roadmap.steps.length()").value(2))
                .andExpect(jsonPath("$.roadmap.steps[0].status").value("NOT_STARTED"));

        mvc.perform(patch("/api/v1/steps/{id}/progress", step1).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED_BY_STUDENT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED_BY_STUDENT"))
                .andExpect(jsonPath("$.selfReported").value(true))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());

        mvc.perform(get("/api/v1/assignments/{id}", assignmentId).session(session))
                .andExpect(jsonPath("$.roadmap.steps[0].status").value("COMPLETED_BY_STUDENT"))
                .andExpect(jsonPath("$.roadmap.steps[1].status").value("NOT_STARTED"));

        mvc.perform(get("/api/v1/assignments").session(session))
                .andExpect(jsonPath("$.items[0].progress.totalSteps").value(2))
                .andExpect(jsonPath("$.items[0].progress.completedSteps").value(1));

        mvc.perform(get("/api/v1/me/statistics").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAssignments").value(1))
                .andExpect(jsonPath("$.assignmentsWithRoadmap").value(1))
                .andExpect(jsonPath("$.totalSteps").value(2))
                .andExpect(jsonPath("$.stepsCompletedByStudent").value(1))
                .andExpect(jsonPath("$.bySubject[0].subject").value("Ngữ văn"))
                .andExpect(jsonPath("$.note").isNotEmpty());

        // Unmark
        mvc.perform(patch("/api/v1/steps/{id}/progress", step1).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(jsonPath("$.completedAt").isEmpty());
    }

    @Test
    void stepEndpointsEnforceOwnership() throws Exception {
        MockHttpSession owner = registerAndLogin(uniqueUsername("sowner"));
        MockHttpSession other = registerAndLogin(uniqueUsername("sother"));
        UUID step = seedRoadmap(createTextAssignment(owner, "Đề của chủ sở hữu.")).get(0).getId();

        mvc.perform(patch("/api/v1/steps/{id}/progress", step).with(csrf()).session(other)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED_BY_STUDENT\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/steps/{id}/messages", step).session(other))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/feedback").with(csrf()).session(other)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"ANSWER_LEAK\",\"stepId\":\"%s\"}".formatted(step)))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/v1/steps/{id}/messages", step).session(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void chatWithoutLlmIsAcceptedAsBackgroundJobAndFeedbackIsStored() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("chat"));
        UUID assignmentId = createTextAssignment(session, "Đề cho kiểm thử chat.");
        UUID step = seedRoadmap(assignmentId).get(0).getId();

        mvc.perform(post("/api/v1/steps/{id}/messages", step).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Em chưa biết nên chọn công thức nào\",\"requestHint\":true}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.jobId").isNotEmpty());

        mvc.perform(post("/api/v1/feedback").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"ANSWER_LEAK\",\"assignmentId\":\"%s\",\"stepId\":\"%s\",\"comment\":\"AI nói luôn kết quả\"}"
                                .formatted(assignmentId, step)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.category").value("ANSWER_LEAK"));
    }
}
