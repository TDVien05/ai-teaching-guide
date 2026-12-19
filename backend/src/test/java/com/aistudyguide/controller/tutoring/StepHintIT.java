package com.aistudyguide.controller.tutoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aistudyguide.IntegrationTestBase;
import com.aistudyguide.common.event.JobEventHub;
import com.aistudyguide.entity.roadmap.Roadmap;
import com.aistudyguide.entity.roadmap.RoadmapStep;
import com.aistudyguide.entity.tutoring.Conversation;
import com.aistudyguide.entity.tutoring.Message;
import com.aistudyguide.repo.roadmap.RoadmapRepository;
import com.aistudyguide.repo.roadmap.RoadmapStepRepository;
import com.aistudyguide.repo.tutoring.ConversationRepository;
import com.aistudyguide.repo.tutoring.MessageRepository;
import com.aistudyguide.services.llm.FakeOpenRouter;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.ArrayList;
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

/**
 * Progressive hints on a step (S1 acceptance criteria). The fake provider answers the tutor calls in order; every
 * test sets its own replies first. Sample content is ca dao.
 */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class StepHintIT extends IntegrationTestBase {

    private static final String QUESTION = "Câu ca dao trên dùng biện pháp tu từ gì ạ?";
    private static final String HINT_ASK = "Em chưa biết bắt đầu từ đâu ạ?";
    private static final String LEAK = "Em xem phần phân tích hình ảnh so sánh nhé.";
    private static final String CLEAN = "Em thử tìm từ nối hai sự vật trong câu ca dao nhé?";
    private static final String OLD_HINT = "Em thử đọc lại hai câu đầu của bài ca dao nhé.";
    private static final String HINT_COMMON_START = "Mức cao hơn chỉ rõ hơn về cách làm";

    static final FakeOpenRouter FAKE;

    static {
        try {
            FAKE = new FakeOpenRouter();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A row of messages for one step: sender, hint type, stored level and body. */
    record Turn(String sender, String feedbackType, Integer hintLevel, String body) {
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
    @Autowired private ConversationRepository conversations;
    @Autowired private MessageRepository messages;
    @Autowired private JdbcClient jdbc;

    // S1-AC1: four hints in a row store levels 1, 2, 3, 3 and each model request carries its level.
    @Test
    void fourHintsEscalateToLevelThreeAndEachRequestNamesItsLevel() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("hint"));
        UUID assignment = createTextAssignment(session, "Đọc bài ca dao về công cha nghĩa mẹ.");
        UUID step = seedStep(assignment);
        FAKE.tutorReplies(CLEAN, CLEAN, CLEAN, CLEAN);
        int before = FAKE.requests().size();

        for (int i = 0; i < 4; i++) {
            assertThat(awaitEnd(hint(session, step, HINT_ASK))).containsEntry("status", "SUCCEEDED");
        }

        assertThat(tutorTurns(step)).extracting(Turn::hintLevel).containsExactly(1, 2, 3, 3);
        assertThat(tutorTurns(step)).extracting(Turn::feedbackType).containsOnly("HINT");
        List<JsonNode> calls = chatCalls(before);
        assertThat(calls).hasSize(4);
        List<String> labels = List.of("mức 1/3", "mức 2/3", "mức 3/3", "mức 3/3");
        for (int i = 0; i < 4; i++) {
            List<String> hintInstructions = hintInstructions(calls.get(i));
            assertThat(hintInstructions).hasSize(1);
            assertThat(hintInstructions.get(0)).contains(labels.get(i)).contains(HINT_COMMON_START);
        }
    }

    // S1-AC2: the step, the assignment list and the statistics all show the four hints received; status is untouched.
    @Test
    void stepListAndStatisticsCountEveryHintReceived() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("hint"));
        UUID assignment = createTextAssignment(session, "Đọc bài ca dao về công cha nghĩa mẹ.");
        UUID step = seedStep(assignment);
        FAKE.tutorReplies(CLEAN, CLEAN, CLEAN, CLEAN);
        for (int i = 0; i < 4; i++) {
            assertThat(awaitEnd(hint(session, step, HINT_ASK))).containsEntry("status", "SUCCEEDED");
        }

        JsonNode stepJson = stepOf(session, assignment, step);
        assertThat(stepJson.path("hintLevel").asInt()).isEqualTo(3);
        assertThat(stepJson.path("hintsRequested").asInt()).isEqualTo(4);
        assertThat(stepJson.path("status").asText()).isEqualTo("NOT_STARTED");
        JsonNode listed = body(mvc.perform(get("/api/v1/assignments").session(session)).andReturn());
        assertThat(listed.path("items").get(0).path("progress").path("hintsRequested").asInt()).isEqualTo(4);
        JsonNode stats = body(mvc.perform(get("/api/v1/me/statistics").session(session)).andReturn());
        assertThat(stats.path("hintsRequested").asInt()).isEqualTo(4);
    }

    // S1-AC3: a normal message stores a reply without a level and changes neither the level nor the count.
    @Test
    void normalMessageGetsNoLevelAndChangesNothing() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("hint"));
        UUID assignment = createTextAssignment(session, "Đọc bài ca dao về công cha nghĩa mẹ.");
        UUID step = seedStep(assignment);
        FAKE.tutorReplies(CLEAN, CLEAN);
        assertThat(awaitEnd(hint(session, step, HINT_ASK))).containsEntry("status", "SUCCEEDED");
        int before = FAKE.requests().size();

        assertThat(awaitEnd(send(session, step, QUESTION, false))).containsEntry("status", "SUCCEEDED");

        Turn normal = tutorTurns(step).get(1);
        assertThat(normal.feedbackType()).isEqualTo("FEEDBACK");
        assertThat(normal.hintLevel()).isNull();
        assertThat(normal.body()).isEqualTo(CLEAN);
        List<JsonNode> calls = chatCalls(before);
        assertThat(calls).hasSize(1);
        assertThat(hintInstructions(calls.get(0))).isEmpty();
        JsonNode stepJson = stepOf(session, assignment, step);
        assertThat(stepJson.path("hintLevel").asInt()).isEqualTo(1);
        assertThat(stepJson.path("hintsRequested").asInt()).isEqualTo(1);
    }

    // S1-AC4: a hint that is blocked twice, or gets two empty replies, changes nothing; the next good hint is level 1.
    @Test
    void blockedOrEmptyHintsCountNothingAndTheNextGoodHintIsLevelOne() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("hint"));
        UUID assignment = createTextAssignment(session, "Đọc bài ca dao về công cha nghĩa mẹ.");
        UUID step = seedStep(assignment);

        FAKE.tutorReplies(LEAK, "Đáp án là phép so sánh.");
        // The question asks for a device name, so the leaking reply is recognised as a leak.
        Map<String, Object> blocked = awaitEnd(hint(session, step, QUESTION));
        assertThat(blocked).containsEntry("status", "FAILED").containsEntry("code", "AI_REPLY_BLOCKED");
        assertThat(stepOf(session, assignment, step).path("hintsRequested").asInt()).isZero();
        assertThat(tutorTurns(step)).isEmpty();

        FAKE.tutorReplies("", "");
        Map<String, Object> empty = awaitEnd(hint(session, step, HINT_ASK));
        assertThat(empty).containsEntry("status", "FAILED").containsEntry("code", "AI_UNAVAILABLE");
        JsonNode unchanged = stepOf(session, assignment, step);
        assertThat(unchanged.path("hintLevel").asInt()).isZero();
        assertThat(unchanged.path("hintsRequested").asInt()).isZero();
        assertThat(tutorTurns(step)).isEmpty();

        FAKE.tutorReplies(CLEAN);
        assertThat(awaitEnd(hint(session, step, HINT_ASK))).containsEntry("status", "SUCCEEDED");
        assertThat(tutorTurns(step)).extracting(Turn::hintLevel).containsExactly(1);
        assertThat(stepOf(session, assignment, step).path("hintLevel").asInt()).isEqualTo(1);
    }

    // S1-AC5: a leaking first reply is replaced by a clean one; the hint counts once and both requests carry level 1.
    @Test
    void leakingFirstReplyIsRetriedWithTheSameLevelAndCountsOnce() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("hint"));
        UUID assignment = createTextAssignment(session, "Đọc bài ca dao về công cha nghĩa mẹ.");
        UUID step = seedStep(assignment);
        FAKE.tutorReplies(LEAK, CLEAN);
        int before = FAKE.requests().size();

        assertThat(awaitEnd(hint(session, step, QUESTION))).containsEntry("status", "SUCCEEDED");

        assertThat(tutorTurns(step)).extracting(Turn::body).containsExactly(CLEAN);
        assertThat(tutorTurns(step)).extracting(Turn::hintLevel).containsExactly(1);
        List<JsonNode> calls = chatCalls(before);
        assertThat(calls).hasSize(2);
        for (JsonNode call : calls) {
            List<String> instructions = hintInstructions(call);
            assertThat(instructions).hasSize(1);
            assertThat(instructions.get(0)).contains("mức 1/3");
        }
        JsonNode stepJson = stepOf(session, assignment, step);
        assertThat(stepJson.path("hintLevel").asInt()).isEqualTo(1);
        assertThat(stepJson.path("hintsRequested").asInt()).isEqualTo(1);
    }

    // S1-AC6: a hint on a completed step counts; status and completedAt stay; later done/not-done keeps level and count.
    @Test
    void hintOnCompletedStepCountsAndMarkingDoneKeepsLevelAndCount() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("hint"));
        UUID assignment = createTextAssignment(session, "Đọc bài ca dao về công cha nghĩa mẹ.");
        UUID step = seedStep(assignment);
        mark(session, step, "COMPLETED_BY_STUDENT");
        // Read back from the GET: the PATCH response keeps nanoseconds that the database does not store.
        String completedAt = stepOf(session, assignment, step).path("completedAt").asText();
        FAKE.tutorReplies(CLEAN);

        assertThat(awaitEnd(hint(session, step, HINT_ASK))).containsEntry("status", "SUCCEEDED");

        JsonNode afterHint = stepOf(session, assignment, step);
        assertThat(afterHint.path("status").asText()).isEqualTo("COMPLETED_BY_STUDENT");
        assertThat(afterHint.path("completedAt").asText()).isEqualTo(completedAt);
        assertThat(afterHint.path("hintLevel").asInt()).isEqualTo(1);
        assertThat(afterHint.path("hintsRequested").asInt()).isEqualTo(1);

        mark(session, step, "IN_PROGRESS");
        JsonNode notDone = stepOf(session, assignment, step);
        assertThat(notDone.path("hintLevel").asInt()).isEqualTo(1);
        assertThat(notDone.path("hintsRequested").asInt()).isEqualTo(1);

        mark(session, step, "COMPLETED_BY_STUDENT");
        JsonNode doneAgain = stepOf(session, assignment, step);
        assertThat(doneAgain.path("hintLevel").asInt()).isEqualTo(1);
        assertThat(doneAgain.path("hintsRequested").asInt()).isEqualTo(1);
    }

    // S1-AC7: two hints posted without waiting both succeed and both count; the level is the highest one stored.
    @Test
    void twoHintsSentTogetherBothCountAndTheLevelIsTheHighestStored() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("hint"));
        UUID assignment = createTextAssignment(session, "Đọc bài ca dao về công cha nghĩa mẹ.");
        UUID step = seedStep(assignment);
        FAKE.tutorReplies(CLEAN, CLEAN);

        UUID first = hint(session, step, HINT_ASK);
        UUID second = hint(session, step, HINT_ASK);

        assertThat(awaitEnd(first)).containsEntry("status", "SUCCEEDED");
        assertThat(awaitEnd(second)).containsEntry("status", "SUCCEEDED");
        List<Integer> levels = tutorTurns(step).stream().map(Turn::hintLevel).toList();
        assertThat(levels).hasSize(2).allSatisfy(level -> assertThat(level).isBetween(1, 2));
        JsonNode stepJson = stepOf(session, assignment, step);
        assertThat(stepJson.path("hintsRequested").asInt()).isEqualTo(2);
        assertThat(stepJson.path("hintLevel").asInt()).isEqualTo(levels.stream().max(Integer::compare).orElseThrow());
    }

    // S1-AC10: a hint message from before the change, with no progress row, does not stop counting from level 1.
    @Test
    void oldHintMessageWithoutCountStartsCountingAtLevelOne() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("hint"));
        UUID assignment = createTextAssignment(session, "Đọc bài ca dao về công cha nghĩa mẹ.");
        UUID step = seedStep(assignment);
        Conversation conversation = conversations.saveAndFlush(new Conversation(assignment, step));
        messages.saveAndFlush(new Message(conversation.getId(), Message.Sender.TUTOR, OLD_HINT,
                Message.FeedbackType.HINT, 1));
        FAKE.tutorReplies(CLEAN);

        assertThat(awaitEnd(hint(session, step, HINT_ASK))).containsEntry("status", "SUCCEEDED");

        assertThat(tutorTurns(step)).extracting(Turn::hintLevel).containsExactly(1, 1);
        JsonNode stepJson = stepOf(session, assignment, step);
        assertThat(stepJson.path("hintLevel").asInt()).isEqualTo(1);
        assertThat(stepJson.path("hintsRequested").asInt()).isEqualTo(1);
    }

    private UUID hint(MockHttpSession session, UUID step, String message) throws Exception {
        return send(session, step, message, true);
    }

    private UUID send(MockHttpSession session, UUID step, String message, boolean requestHint) throws Exception {
        return UUID.fromString(body(mvc.perform(post("/api/v1/steps/{id}/messages", step).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("message", message, "requestHint", requestHint))))
                .andExpect(status().isAccepted()).andReturn()).get("jobId").asText());
    }

    private JsonNode mark(MockHttpSession session, UUID step, String status) throws Exception {
        return body(mvc.perform(patch("/api/v1/steps/{id}/progress", step).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"%s\"}".formatted(status)))
                .andExpect(status().isOk()).andReturn());
    }

    private JsonNode stepOf(MockHttpSession session, UUID assignment, UUID step) throws Exception {
        JsonNode detail = body(mvc.perform(get("/api/v1/assignments/{id}", assignment).session(session)).andReturn());
        for (JsonNode candidate : detail.path("roadmap").path("steps")) {
            if (step.toString().equals(candidate.path("id").asText())) {
                return candidate;
            }
        }
        throw new AssertionError("step not in assignment: " + step);
    }

    /** The system instructions that name a hint level in one model request. */
    private static List<String> hintInstructions(JsonNode call) {
        List<String> found = new ArrayList<>();
        for (JsonNode message : call.path("messages")) {
            String content = message.path("content").asText();
            if ("system".equals(message.path("role").asText()) && content.contains("gợi ý mức")) {
                found.add(content);
            }
        }
        return found;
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

    /** Every message of the step's chat, oldest first. */
    private List<Turn> tutorTurns(UUID step) {
        return jdbc.sql("select m.sender, m.feedback_type, m.hint_level, m.body from messages m "
                        + "join conversations c on c.id = m.conversation_id "
                        + "where c.step_id = ? and m.sender = 'TUTOR' order by m.created_at")
                .param(step)
                .query((rs, row) -> new Turn(rs.getString("sender"), rs.getString("feedback_type"),
                        (Integer) rs.getObject("hint_level"), rs.getString("body")))
                .list();
    }

    private UUID seedStep(UUID assignmentId) {
        Roadmap roadmap = roadmaps.saveAndFlush(new Roadmap(assignmentId, "1.0", "Cảm nhận ca dao",
                "Biết nêu cảm nhận có dẫn chứng", 1));
        return steps.saveAndFlush(new RoadmapStep(roadmap.getId(), 1, "Đọc kĩ hai câu ca dao",
                "Nhận ra hình ảnh được dùng", "Gạch chân hình ảnh trong bài", "Hình ảnh nào gợi cho em suy nghĩ?",
                "Em đã chỉ ra hình ảnh chưa?")).getId();
    }
}
