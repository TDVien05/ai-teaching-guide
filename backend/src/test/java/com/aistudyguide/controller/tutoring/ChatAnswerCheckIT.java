package com.aistudyguide.controller.tutoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aistudyguide.IntegrationTestBase;
import com.aistudyguide.common.event.JobEventHub;
import com.aistudyguide.entity.roadmap.Roadmap;
import com.aistudyguide.entity.roadmap.RoadmapStep;
import com.aistudyguide.repo.roadmap.RoadmapRepository;
import com.aistudyguide.repo.roadmap.RoadmapStepRepository;
import com.aistudyguide.services.llm.FakeOpenRouter;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** Both tutor chats against a fake provider whose replies leak the answer. Sample content is ca dao. */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ChatAnswerCheckIT extends IntegrationTestBase {

    private static final String QUESTION = "Câu ca dao trên dùng biện pháp tu từ gì ạ?";
    private static final String LEAK = "Em xem phần phân tích hình ảnh so sánh nhé.";
    private static final String CLEAN = "Em thử tìm từ nối hai sự vật trong câu ca dao nhé?";

    static final FakeOpenRouter FAKE;

    static {
        try {
            FAKE = new FakeOpenRouter();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void openRouter(DynamicPropertyRegistry registry) {
        registry.add("app.llm.base-url", FAKE::baseUrl);
        registry.add("app.llm.api-key", () -> FakeOpenRouter.API_KEY);
        registry.add("app.llm.model", () -> FakeOpenRouter.VISION_MODEL);
    }

    @AfterAll
    static void stop() {
        FAKE.close();
    }

    @MockitoSpyBean private JobEventHub events;
    @Autowired private RoadmapRepository roadmaps;
    @Autowired private RoadmapStepRepository steps;
    @Autowired private JdbcClient jdbc;

    @Test
    void stepChatAsksOnceMoreAndStoresOnlyTheCleanReply() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("leak"));
        UUID step = seedStep(createTextAssignment(session, "Đọc bài ca dao về công cha nghĩa mẹ."));
        FAKE.tutorReplies(LEAK, CLEAN);
        int before = FAKE.requests().size();

        UUID job = stepChat(session, step, QUESTION);

        assertThat(awaitEnd(job)).containsEntry("status", "SUCCEEDED");
        assertThat(tutorMessages(step)).containsExactly(CLEAN);
        List<JsonNode> calls = chatCalls(before);
        assertThat(calls).hasSize(2);
        // The correction names the kind of mistake, and neither the rejected reply nor the forbidden word is added.
        JsonNode added = calls.get(1).path("messages").get(calls.get(1).path("messages").size() - 1);
        assertThat(added.path("role").asText()).isEqualTo("system");
        assertThat(added.path("content").asText()).contains("yêu cầu em tự tìm").doesNotContain("so sánh");
        assertThat(calls.get(1).toString()).doesNotContain(LEAK);
    }

    @Test
    void stepChatWithholdsAReplyThatLeaksTwice() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("leak"));
        UUID step = seedStep(createTextAssignment(session, "Đọc bài ca dao về công cha nghĩa mẹ."));
        FAKE.tutorReplies(LEAK, "Đáp án là phép so sánh.", CLEAN);
        int before = FAKE.requests().size();

        UUID job = stepChat(session, step, QUESTION);

        Map<String, Object> end = awaitEnd(job);
        assertThat(end).containsEntry("status", "FAILED").containsEntry("code", "AI_REPLY_BLOCKED");
        assertThat(end.toString()).doesNotContain("so sánh");
        assertThat(tutorMessages(step)).isEmpty();
        assertThat(chatCalls(before)).hasSize(2);
    }

    @Test
    void generalChatNeverPublishesALeakingReply() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("leak"));
        FAKE.tutorReplies(LEAK, LEAK);
        UUID job = generalChat(session, "Câu ca dao \"Công cha như núi Thái Sơn\" dùng biện pháp tu từ gì ạ?");

        Map<String, Object> end = awaitEnd(job);
        assertThat(end).containsEntry("code", "AI_REPLY_BLOCKED").doesNotContainKey("body");
        assertThat(end.toString()).doesNotContain("so sánh");

        FAKE.tutorReplies(LEAK, CLEAN);
        assertThat(awaitEnd(generalChat(session, QUESTION))).containsEntry("body", CLEAN);
    }

    private UUID generalChat(MockHttpSession session, String message) throws Exception {
        return UUID.fromString(body(mvc.perform(post("/api/v1/chat").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("message", message))))
                .andExpect(status().isAccepted()).andReturn()).get("jobId").asText());
    }

    private UUID stepChat(MockHttpSession session, UUID step, String message) throws Exception {
        return UUID.fromString(body(mvc.perform(post("/api/v1/steps/{id}/messages", step).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("message", message, "requestHint", false))))
                .andExpect(status().isAccepted()).andReturn()).get("jobId").asText());
    }

    /** The event that ends a job, as it would be sent to the student's browser. */
    @SuppressWarnings("unchecked")
    private Map<String, Object> awaitEnd(UUID job) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 30_000;
        while (System.currentTimeMillis() < deadline) {
            ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
            verify(events, atLeastOnce()).publish(any(), eq("job"), (Map<String, Object>) published.capture());
            for (Object value : published.getAllValues()) {
                Map<String, Object> event = (Map<String, Object>) value;
                if (job.equals(event.get("jobId")) && !"QUEUED".equals(event.get("status"))) {
                    return event;
                }
            }
            Thread.sleep(100);
        }
        throw new AssertionError("job did not finish: " + job);
    }

    private List<JsonNode> chatCalls(int from) {
        List<FakeOpenRouter.Recorded> all = FAKE.requests();
        return all.subList(from, all.size()).stream().filter(r -> r.path().endsWith("/chat/completions"))
                .map(FakeOpenRouter.Recorded::body).toList();
    }

    private List<String> tutorMessages(UUID step) {
        return jdbc.sql("select m.body from messages m join conversations c on c.id = m.conversation_id "
                        + "where c.step_id = ? and m.sender = 'TUTOR'")
                .param(step).query(String.class).list();
    }

    private UUID seedStep(UUID assignmentId) {
        Roadmap roadmap = roadmaps.saveAndFlush(new Roadmap(assignmentId, "1.0", "Cảm nhận ca dao",
                "Biết nêu cảm nhận có dẫn chứng", 1));
        return steps.saveAndFlush(new RoadmapStep(roadmap.getId(), 1, "Đọc kĩ hai câu ca dao",
                "Nhận ra hình ảnh được dùng", "Gạch chân hình ảnh trong bài", "Hình ảnh nào gợi cho em suy nghĩ?",
                "Em đã chỉ ra hình ảnh chưa?")).getId();
    }
}
