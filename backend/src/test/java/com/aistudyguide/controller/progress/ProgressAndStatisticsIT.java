package com.aistudyguide.controller.progress;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aistudyguide.IntegrationTestBase;
import com.aistudyguide.common.event.JobEventHub;
import com.aistudyguide.entity.progress.StepProgress;
import com.aistudyguide.entity.roadmap.Roadmap;
import com.aistudyguide.entity.roadmap.RoadmapStep;
import com.aistudyguide.entity.tutoring.Conversation;
import com.aistudyguide.entity.tutoring.Message;
import com.aistudyguide.repo.auth.UserRepository;
import com.aistudyguide.repo.progress.StepProgressRepository;
import com.aistudyguide.repo.roadmap.RoadmapRepository;
import com.aistudyguide.repo.roadmap.RoadmapStepRepository;
import com.aistudyguide.repo.tutoring.ConversationRepository;
import com.aistudyguide.repo.tutoring.MessageRepository;
import com.aistudyguide.services.auth.TeacherSeedProperties;
import com.aistudyguide.services.auth.TeacherSeeder;
import com.aistudyguide.services.progress.ProgressService;
import com.fasterxml.jackson.databind.JsonNode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Roadmaps are only created by the LLM (Phase 2), so this test inserts a sample roadmap directly into the DB to check
 * progress, ownership and statistics. It is a test fixture, not data shown in the app.
 */
class ProgressAndStatisticsIT extends IntegrationTestBase {

    @Autowired
    RoadmapRepository roadmaps;

    @Autowired
    RoadmapStepRepository steps;

    @Autowired
    StepProgressRepository progress;

    @Autowired
    ProgressService progressService;

    @Autowired
    ConversationRepository conversations;

    @Autowired
    MessageRepository messages;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    UserRepository users;

    @Autowired
    PasswordEncoder passwordEncoder;

    /** Hint and chat jobs publish their events here; the rejected requests must publish none. */
    @MockitoSpyBean
    JobEventHub events;

    private static final String TEACHER_PASSWORD = "mat-khau-giang-vien-thu";

    /** Step chat messages carry their number in the body, so the tests can read the order back from the API. */
    private static final Pattern MESSAGE_NUMBER = Pattern.compile("Tin nhắn (\\d+):");
    private static final Instant HISTORY_START = Instant.parse("2026-12-01T08:00:00Z");

    // S2-AC1: with 50 messages page 0 holds all of them, oldest first, and page 1 is empty.
    @Test
    void stepChatWithFiftyMessagesFitsOnTheNewestPage() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("hist50"));
        UUID assignment = createTextAssignment(session, "Đọc bài ca dao về công cha nghĩa mẹ.");
        UUID step = seedRoadmap(assignment).get(0).getId();
        UUID chat = seedChat(assignment, step);
        for (int n = 1; n <= 50; n++) {
            insertMessage(chat, n, HISTORY_START.plusSeconds(n * 60L));
        }

        JsonNode page0 = messagePage(session, step, 0, 50);
        assertThat(numbers(page0)).isEqualTo(range(1, 50));
        assertThat(page0.get("totalPages").asInt()).isEqualTo(1);
        assertThat(numbers(messagePage(session, step, 1, 50))).isEmpty();
    }

    // S2-AC2: with 51 messages page 0 holds 2..51 and page 1 holds message 1; a size above 50 is capped to 50.
    @Test
    void olderMessagesArePagedBehindTheNewestFiftyInTimeOrder() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("hist51"));
        UUID assignment = createTextAssignment(session, "Đọc bài ca dao về công cha nghĩa mẹ.");
        UUID step = seedRoadmap(assignment).get(0).getId();
        UUID chat = seedChat(assignment, step);
        for (int n = 1; n <= 51; n++) {
            insertMessage(chat, n, HISTORY_START.plusSeconds(n * 60L));
        }

        assertThat(numbers(messagePage(session, step, 0, 50))).isEqualTo(range(2, 51));
        assertThat(numbers(messagePage(session, step, 1, 50))).isEqualTo(List.of(1));

        JsonNode capped = messagePage(session, step, 0, 500);
        assertThat(numbers(capped)).isEqualTo(range(2, 51));
        assertThat(capped.get("totalPages").asInt()).isEqualTo(2);
    }

    // S2-AC3: 60 messages share one created_at and size 25 splits them across pages: every message comes back
    // exactly once, and a second call gives the same order.
    @Test
    void messagesWithTheSameTimeAcrossAPageBorderAreNeitherLostNorRepeated() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("histtie"));
        UUID assignment = createTextAssignment(session, "Đọc bài ca dao về công cha nghĩa mẹ.");
        UUID step = seedRoadmap(assignment).get(0).getId();
        UUID chat = seedChat(assignment, step);
        for (int n = 1; n <= 60; n++) {
            insertMessage(chat, n, HISTORY_START);
        }
        List<String> stored = jdbc.sql("select id::text from messages where conversation_id = ? order by id desc")
                .param(chat).query(String.class).list();

        List<String> firstPass = idsByPage(session, step, 25);
        List<String> secondPass = idsByPage(session, step, 25);

        assertThat(firstPass).hasSize(60).doesNotHaveDuplicates();
        // Newest first means highest id first here; each page is then turned around.
        List<String> expected = new ArrayList<>();
        for (int from = 0; from < stored.size(); from += 25) {
            expected.addAll(stored.subList(from, Math.min(from + 25, stored.size())).reversed());
        }
        assertThat(firstPass).isEqualTo(expected);
        assertThat(secondPass).isEqualTo(firstPass);
    }

    // S2-AC4: signed-out gets 401, another student 404 and a teacher 403, on the newest page and on page=1.
    @Test
    void stepChatHistoryIsOnlyForTheOwnerAlsoOnOlderPages() throws Exception {
        MockHttpSession owner = registerAndLogin(uniqueUsername("hsowner"));
        MockHttpSession other = registerAndLogin(uniqueUsername("hsother"));
        MockHttpSession teacher = teacherSession();
        UUID assignment = createTextAssignment(owner, "Đề của chủ sở hữu.");
        UUID step = seedRoadmap(assignment).get(0).getId();
        UUID chat = seedChat(assignment, step);
        for (int n = 1; n <= 51; n++) {
            insertMessage(chat, n, HISTORY_START.plusSeconds(n * 60L));
        }

        for (int page : List.of(0, 1)) {
            String url = "/api/v1/steps/{id}/messages?page={page}";
            mvc.perform(get(url, step, page)).andExpect(status().isUnauthorized());
            mvc.perform(get(url, step, page).session(other)).andExpect(status().isNotFound());
            mvc.perform(get(url, step, page).session(teacher)).andExpect(status().isForbidden());
            mvc.perform(get(url, step, page).session(owner))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items.length()").value(page == 0 ? 50 : 1));
        }
    }

    private UUID seedChat(UUID assignment, UUID step) {
        return conversations.saveAndFlush(new Conversation(assignment, step)).getId();
    }

    /** Inserts a message with an explicit created_at; the entity's created_at is generated, so JdbcClient is used. */
    private void insertMessage(UUID conversation, int number, Instant createdAt) {
        jdbc.sql("insert into messages (conversation_id, sender, body, created_at) values (?, ?, ?, ?)")
                .param(conversation)
                .param(number % 2 == 0 ? "TUTOR" : "STUDENT")
                .param("Tin nhắn " + number + ": công cha như núi Thái Sơn")
                .param(Timestamp.from(createdAt))
                .update();
    }

    private JsonNode messagePage(MockHttpSession session, UUID step, int page, int size) throws Exception {
        return body(mvc.perform(get("/api/v1/steps/{id}/messages?page={page}&size={size}", step, page, size)
                        .session(session))
                .andExpect(status().isOk())
                .andReturn());
    }

    /** Message numbers in the order the page returned them. */
    private List<Integer> numbers(JsonNode page) {
        List<Integer> out = new ArrayList<>();
        for (JsonNode item : page.get("items")) {
            Matcher m = MESSAGE_NUMBER.matcher(item.get("body").asText());
            assertThat(m.find()).isTrue();
            out.add(Integer.parseInt(m.group(1)));
        }
        return out;
    }

    /** Every message id, page after page, as the client walks the history. */
    private List<String> idsByPage(MockHttpSession session, UUID step, int size) throws Exception {
        int pages = messagePage(session, step, 0, size).get("totalPages").asInt();
        assertThat(pages).isEqualTo(3);
        List<String> ids = new ArrayList<>();
        for (int page = 0; page < pages; page++) {
            for (JsonNode item : messagePage(session, step, page, size).get("items")) {
                ids.add(item.get("id").asText());
            }
        }
        return ids;
    }

    private static List<Integer> range(int from, int to) {
        return IntStream.rangeClosed(from, to).boxed().toList();
    }

    // S1-AC8: parallel hints and status changes on a step with no row leave one row with the right level and count.
    @Test
    void hintsAndStatusChangesInParallelOnAStepWithoutRowKeepOneRowAndAllCounts() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("race"));
        UUID userId = UUID.fromString(body(mvc.perform(get("/api/v1/me").session(session)).andReturn())
                .get("id").asText());
        UUID step = seedRoadmap(createTextAssignment(session, "Đọc bài ca dao về công cha nghĩa mẹ.")).get(0).getId();
        assertThat(progress.findByUserIdAndStepId(userId, step)).isEmpty();

        int hints = 20;
        int updates = 20;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<?>> calls = new ArrayList<>();
            for (int i = 0; i < hints; i++) {
                calls.add(pool.submit(() -> {
                    start.await();
                    tx.executeWithoutResult(status -> progress.recordHint(userId, step, 3));
                    return null;
                }));
            }
            for (int i = 0; i < updates; i++) {
                // Alternate, because Hibernate writes nothing when the status stays the same.
                StepProgress.Status next = i % 2 == 0 ? StepProgress.Status.IN_PROGRESS
                        : StepProgress.Status.COMPLETED_BY_STUDENT;
                calls.add(pool.submit(() -> {
                    start.await();
                    progressService.update(userId, step, next);
                    return null;
                }));
            }
            start.countDown();
            // Future.get rethrows any failure from a call, so every call must succeed.
            for (Future<?> call : calls) {
                call.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        Map<String, Object> row = jdbc.sql("select count(*) as rows_found, max(hint_level) as level, "
                        + "max(hints_requested) as hints, max(status) as status from step_progress where step_id = ?")
                .param(step).query().singleRow();
        assertThat(((Number) row.get("rows_found")).intValue()).isEqualTo(1);
        assertThat(((Number) row.get("level")).intValue()).isEqualTo(3);
        assertThat(((Number) row.get("hints")).intValue()).isEqualTo(hints);
        assertThat(row.get("status")).isIn("IN_PROGRESS", "COMPLETED_BY_STUDENT");
    }

    // S1-AC8: the interleaving that would lose a hint, in a fixed order: read the row, save a hint, write the status.
    @Test
    void aHintSavedBetweenReadingAndWritingTheStatusIsNotLost() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("race"));
        UUID userId = UUID.fromString(body(mvc.perform(get("/api/v1/me").session(session)).andReturn())
                .get("id").asText());
        UUID step = seedRoadmap(createTextAssignment(session, "Đọc bài ca dao về công cha nghĩa mẹ.")).get(0).getId();
        progressService.update(userId, step, StepProgress.Status.IN_PROGRESS);
        TransactionTemplate separate = new TransactionTemplate(tx.getTransactionManager());
        separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        tx.executeWithoutResult(status -> {
            StepProgress loaded = progress.findByUserIdAndStepId(userId, step).orElseThrow();
            separate.executeWithoutResult(inner -> progress.recordHint(userId, step, 2));
            loaded.changeStatus(StepProgress.Status.COMPLETED_BY_STUDENT, Instant.now());
        });

        StepProgress stored = progress.findByUserIdAndStepId(userId, step).orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(StepProgress.Status.COMPLETED_BY_STUDENT);
        assertThat(stored.getHintLevel()).isEqualTo(2);
        assertThat(stored.getHintsRequested()).isEqualTo(1);
    }

    // S1-AC9: a hint request is refused for signed-out users, teachers and other students, and nothing changes.
    @Test
    void hintRequestsFromOthersAreRefusedAndTheOwnersLevelCountAndMessagesStayAsTheyWere() throws Exception {
        MockHttpSession owner = registerAndLogin(uniqueUsername("howner"));
        MockHttpSession other = registerAndLogin(uniqueUsername("hother"));
        MockHttpSession teacher = teacherSession();
        UUID assignment = createTextAssignment(owner, "Đọc bài ca dao về công cha nghĩa mẹ.");
        UUID step = seedRoadmap(assignment).get(0).getId();
        // The owner already has two hints and one tutor hint reply.
        UUID ownerId = ownerId(owner);
        tx.executeWithoutResult(status -> {
            progress.recordHint(ownerId, step, 2);
            progress.recordHint(ownerId, step, 2);
        });
        Conversation conversation = conversations.saveAndFlush(new Conversation(assignment, step));
        messages.saveAndFlush(new Message(conversation.getId(), Message.Sender.TUTOR, "Em thử đọc lại hai câu đầu nhé.",
                Message.FeedbackType.HINT, 2));
        String before = stepAndMessages(owner, assignment, step);
        clearInvocations(events);

        String requestBody = "{\"message\":\"Em chưa biết bắt đầu từ đâu\",\"requestHint\":true}";
        mvc.perform(post("/api/v1/steps/{id}/messages", step).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(requestBody))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/steps/{id}/messages", step).with(csrf()).session(teacher)
                        .contentType(MediaType.APPLICATION_JSON).content(requestBody))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/steps/{id}/messages", step).with(csrf()).session(other)
                        .contentType(MediaType.APPLICATION_JSON).content(requestBody))
                .andExpect(status().isNotFound());

        // Refused requests never start a job, so there is no job event to wait for.
        verify(events, never()).publish(any(), eq("job"), any());
        assertThat(stepAndMessages(owner, assignment, step)).isEqualTo(before);
        mvc.perform(get("/api/v1/assignments/{id}", assignment).session(owner))
                .andExpect(jsonPath("$.roadmap.steps[0].hintLevel").value(2))
                .andExpect(jsonPath("$.roadmap.steps[0].hintsRequested").value(2));
    }

    /** The owner's step as the app shows it, plus the messages of its chat, so a change in either shows. */
    private String stepAndMessages(MockHttpSession owner, UUID assignment, UUID step) throws Exception {
        String detail = mvc.perform(get("/api/v1/assignments/{id}", assignment).session(owner))
                .andReturn().getResponse().getContentAsString();
        String chat = mvc.perform(get("/api/v1/steps/{id}/messages", step).session(owner))
                .andReturn().getResponse().getContentAsString();
        return detail + "\n" + chat;
    }

    private UUID ownerId(MockHttpSession session) throws Exception {
        return UUID.fromString(body(mvc.perform(get("/api/v1/me").session(session)).andReturn()).get("id").asText());
    }

    private MockHttpSession teacherSession() throws Exception {
        String username = uniqueUsername("gv");
        new TeacherSeeder(users, passwordEncoder, new TeacherSeedProperties(username, TEACHER_PASSWORD)).run(null);
        return (MockHttpSession) mvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("username", username, "password", TEACHER_PASSWORD))))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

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

    // S3-AC1: a PATCH from a signed-out visitor (401), a teacher (403) or another student (404) changes nothing;
    // the owner's status and completed_at stay as they were.
    @Test
    void progressPatchFromStrangersChangesNothingOfTheOwnersStep() throws Exception {
        MockHttpSession owner = registerAndLogin(uniqueUsername("s3owner"));
        MockHttpSession other = registerAndLogin(uniqueUsername("s3other"));
        MockHttpSession teacher = teacherSession();
        UUID assignment = createTextAssignment(owner, "Đề của chủ sở hữu.");
        UUID step = seedRoadmap(assignment).get(0).getId();
        UUID ownerId = ownerId(owner);
        mvc.perform(patch("/api/v1/steps/{id}/progress", step).with(csrf()).session(owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED_BY_STUDENT\"}"))
                .andExpect(status().isOk());
        StepProgress before = progress.findByUserIdAndStepId(ownerId, step).orElseThrow();
        assertThat(before.getStatus()).isEqualTo(StepProgress.Status.COMPLETED_BY_STUDENT);
        assertThat(before.getCompletedAt()).isNotNull();

        String attempt = "{\"status\":\"IN_PROGRESS\"}";
        mvc.perform(patch("/api/v1/steps/{id}/progress", step).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(attempt))
                .andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/v1/steps/{id}/progress", step).with(csrf()).session(teacher)
                        .contentType(MediaType.APPLICATION_JSON).content(attempt))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/steps/{id}/progress", step).with(csrf()).session(other)
                        .contentType(MediaType.APPLICATION_JSON).content(attempt))
                .andExpect(status().isNotFound());

        StepProgress after = progress.findByUserIdAndStepId(ownerId, step).orElseThrow();
        assertThat(after.getStatus()).isEqualTo(StepProgress.Status.COMPLETED_BY_STUDENT);
        assertThat(after.getCompletedAt()).isEqualTo(before.getCompletedAt());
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
