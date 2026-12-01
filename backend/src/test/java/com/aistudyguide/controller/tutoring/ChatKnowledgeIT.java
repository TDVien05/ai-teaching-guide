package com.aistudyguide.controller.tutoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aistudyguide.IntegrationTestBase;
import com.aistudyguide.entity.roadmap.Roadmap;
import com.aistudyguide.entity.roadmap.RoadmapStep;
import com.aistudyguide.repo.knowledge.GraphDocument;
import com.aistudyguide.repo.knowledge.KnowledgeGraphStore;
import com.aistudyguide.repo.roadmap.RoadmapRepository;
import com.aistudyguide.repo.roadmap.RoadmapStepRepository;
import com.aistudyguide.services.llm.FakeOpenRouter;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

/**
 * What both tutor chats send to the model: passages of the student's own files and entries of a real Neo4j graph. The
 * provider is a fake over real HTTP; all sample content is self-written or ca dao.
 */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@ExtendWith(OutputCaptureExtension.class)
class ChatKnowledgeIT extends IntegrationTestBase {

    private static final String BLOCK = "<tham_khao>";

    static final FakeOpenRouter FAKE;
    static final GenericContainer<?> NEO4J = new GenericContainer<>(DockerImageName.parse("neo4j:2026.10.2-community"))
            .withEnv("NEO4J_AUTH", "neo4j/test-password-123")
            .withExposedPorts(7687)
            .waitingFor(Wait.forLogMessage(".*Started\\..*\\n", 1).withStartupTimeout(Duration.ofMinutes(3)));

    static {
        try {
            FAKE = new FakeOpenRouter();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        NEO4J.start();
    }

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        registry.add("app.llm.base-url", FAKE::baseUrl);
        registry.add("app.llm.api-key", () -> FakeOpenRouter.API_KEY);
        registry.add("app.llm.model", () -> FakeOpenRouter.VISION_MODEL);
        registry.add("app.knowledge.neo4j-uri",
                () -> "bolt://" + NEO4J.getHost() + ":" + NEO4J.getMappedPort(7687));
        registry.add("app.knowledge.neo4j-password", () -> "test-password-123");
    }

    @AfterAll
    static void stop() {
        FAKE.close();
        NEO4J.stop();
    }

    @Autowired private KnowledgeGraphStore graph;
    @Autowired private RoadmapRepository roadmaps;
    @Autowired private RoadmapStepRepository steps;
    @Autowired private JdbcClient jdbc;

    @BeforeEach
    void seedGraph() {
        graph.replace(new GraphDocument(UUID.fromString("00000000-0000-0000-0000-000000000001"),
                "Tên tệp do quản trị đặt", 6, List.of(new GraphDocument.LessonNode(1, "Khu vườn nhỏ",
                List.of(new GraphDocument.TextNode("t1", "Cây khế sau nhà", "Mai Lan", "Truyện ngắn",
                        new GraphDocument.Quote(1, "Sau nhà em có một cây khế."))),
                List.of(new GraphDocument.ExerciseNode("DOC", 2,
                        new GraphDocument.Quote(2, "Tìm hai từ láy trong đoạn văn thứ nhất."),
                        List.of("WORD_STRUCTURE"), List.of("t1"), List.of("từ láy")))))));
    }

    @Test
    void generalChatSendsTheMatchingBookEntryWithoutAnswerBearingLabels() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("kgen"));

        JsonNode request = generalChat(session, "Giúp em câu 2 của văn bản Cây khế sau nhà");

        assertThat(block(request)).contains("<sach trang_thai=\"khop\">")
                .contains("Lớp 6, Bài 1 \"Khu vườn nhỏ\"")
                .contains("Tìm hai từ láy trong đoạn văn thứ nhất.")
                .doesNotContain("Truyện ngắn").doesNotContain("Mai Lan").doesNotContain("Tên tệp do quản trị đặt");
        assertThat(request.path("messages").path(0).path("content").asText()).contains("mo_ho");
        JsonNode last = request.path("messages").get(request.path("messages").size() - 1);
        assertThat(last.path("content").asText()).startsWith("Giúp em câu 2");
    }

    @Test
    void generalChatSearchesOnlyTheStudentsOwnContent() throws Exception {
        MockHttpSession owner = registerAndLogin(uniqueUsername("kown"));
        MockHttpSession other = registerAndLogin(uniqueUsername("koth"));
        UUID assignment = createTextAssignment(owner, "Cảm nhận về bài ca dao.");
        addFileChunk(assignment, "Công cha như núi Thái Sơn, nghĩa mẹ như nước trong nguồn.");

        assertThat(block(generalChat(owner, "Hình ảnh núi Thái Sơn gợi điều gì")))
                .contains("<tai_lieu_cua_em trang_thai=\"khop\">").contains("nghĩa mẹ như nước");

        JsonNode foreign = generalChat(other, "Hình ảnh núi Thái Sơn gợi điều gì vậy");
        assertThat(foreign.toString()).doesNotContain("nghĩa mẹ như nước").doesNotContain(BLOCK + "\\n");
    }

    @Test
    void stepChatUsesOnlyTheFilesOfThatAssignmentUntilTheyAreDeleted() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("kstep"));
        UUID assignment = createTextAssignment(session, "Phân tích bài ca dao về công ơn cha mẹ.");
        UUID elsewhere = createTextAssignment(session, "Một đề khác.");
        UUID attachment = addFileChunk(assignment, "Núi Thái Sơn là hình ảnh trong tệp của bài đang làm.");
        addFileChunk(elsewhere, "Núi Thái Sơn xuất hiện trong tệp của bài khác.");
        UUID step = seedStep(assignment);

        JsonNode first = stepChat(session, step, "Em chưa rõ hình ảnh núi Thái Sơn");
        assertThat(first.path("reasoning").path("enabled").asBoolean(true)).isFalse();
        String sent = block(first);
        assertThat(sent).contains("tệp của bài đang làm").doesNotContain("tệp của bài khác")
                // The confirmed prompt is already in the system prompt.
                .doesNotContain("Phân tích bài ca dao");

        mvc.perform(delete("/api/v1/assignments/{a}/attachments/{f}", assignment, attachment)
                        .with(csrf()).session(session))
                .andExpect(status().is2xxSuccessful());
        JsonNode after = stepChat(session, step, "Núi Thái Sơn nói về ai");
        assertThat(after.toString()).doesNotContain("tệp của bài đang làm").doesNotContain("tệp của bài khác");
    }

    @Test
    void nothingIsAddedWhenNothingMatches() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("knone"));

        JsonNode request = generalChat(session, "Em chưa biết bắt đầu từ đâu");

        assertThat(request.path("reasoning").path("enabled").asBoolean(true)).isFalse();

        assertThat(request.path("messages")).hasSize(2);
    }

    @Test
    void externalCallsAreLoggedUnderTheRequestIdWithoutAnyContent(CapturedOutput output) throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("klog"));
        UUID assignment = createTextAssignment(session, "Cảm nhận về bài ca dao.");
        UUID attachment = addFileChunk(assignment, "Công cha như núi Thái Sơn, đoạn riêng trong tệp.");
        UUID step = seedStep(assignment);
        int from = output.getOut().length();
        String requestId = "log-test-" + UUID.randomUUID();
        mvc.perform(post("/api/v1/chat").with(csrf()).session(session).header("X-Request-Id", requestId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("message",
                                "Giúp em câu 2 của văn bản Cây khế sau nhà và núi Thái Sơn"))))
                .andExpect(status().isAccepted());
        long deadline = System.currentTimeMillis() + 30_000;
        while (!output.getOut().substring(from).contains("Chat job succeeded")) {
            assertThat(System.currentTimeMillis()).isLessThan(deadline);
            Thread.sleep(100);
        }

        String logs = output.getOut().substring(from);
        for (String expected : List.of("Chat job started", "Content search:", "Neo4j call: operation=readCatalog",
                "Neo4j result: operation=readCatalog status=ok", "Knowledge graph lookup: status=MATCH",
                "Chat context: scope=general", "AI chat call: task=GENERAL_CHAT",
                "AI HTTP request: method=POST path=/chat/completions", "AI HTTP response: path=/chat/completions",
                "AI chat result: task=GENERAL_CHAT")) {
            assertThat(logs.lines().filter(line -> line.contains(expected)).toList()).as(expected).isNotEmpty()
                    .allMatch(line -> line.contains(requestId));
        }
        stepChat(session, step, "Em chưa rõ hình ảnh núi Thái Sơn");
        while (!output.getOut().substring(from).contains("Step chat job succeeded")) {
            assertThat(System.currentTimeMillis()).isLessThan(deadline);
            Thread.sleep(100);
        }
        logs = output.getOut().substring(from);
        assertThat(logs).contains("Chat context: scope=step").doesNotContain("Em chưa rõ")
                .doesNotContain("Tìm hình ảnh so sánh").doesNotContain(assignment.toString())
                .doesNotContain(step.toString()).doesNotContain(attachment.toString());

        // The message, the student's file, the graph, the model's reply and the API key never reach the log.
        assertThat(logs).doesNotContain("Cây khế").doesNotContain("Thái Sơn").doesNotContain("Giúp em")
                .doesNotContain("từ láy").doesNotContain("Khu vườn").doesNotContain("đoạn riêng")
                .doesNotContain(FakeOpenRouter.TRANSCRIBED).doesNotContain(FakeOpenRouter.API_KEY);
    }

    private JsonNode generalChat(MockHttpSession session, String message) throws Exception {
        int before = FAKE.requests().size();
        mvc.perform(post("/api/v1/chat").with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("message", message))))
                .andExpect(status().isAccepted());
        return awaitChatRequest(before);
    }

    private JsonNode stepChat(MockHttpSession session, UUID step, String message) throws Exception {
        int before = FAKE.requests().size();
        mvc.perform(post("/api/v1/steps/{id}/messages", step).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("message", message, "requestHint", false))))
                .andExpect(status().isAccepted());
        JsonNode request = awaitChatRequest(before);
        // The reference block is model input only: it is never stored with the conversation.
        assertThat(jdbc.sql("select count(*) from messages where body like '%<tham_khao>%'").query(Long.class).single())
                .isZero();
        return request;
    }

    private JsonNode awaitChatRequest(int before) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 30_000;
        while (System.currentTimeMillis() < deadline) {
            List<FakeOpenRouter.Recorded> all = FAKE.requests();
            var found = all.subList(before, all.size()).stream()
                    .filter(r -> r.path().endsWith("/chat/completions")).findFirst();
            if (found.isPresent()) {
                return found.get().body();
            }
            Thread.sleep(100);
        }
        throw new AssertionError("the tutor model was not called");
    }

    private static String block(JsonNode request) {
        for (JsonNode message : request.path("messages")) {
            String content = message.path("content").asText();
            if (message.path("role").asText().equals("user") && content.contains(BLOCK)) {
                return content;
            }
        }
        throw new AssertionError("no reference block in " + request);
    }

    /** A processed file with one chunk, without running the ingest pipeline. */
    private UUID addFileChunk(UUID assignmentId, String content) {
        UUID attachment = UUID.randomUUID();
        jdbc.sql("""
                        insert into attachments (id, assignment_id, storage_key, media_type, size_bytes, scan_status,
                                                 extraction_status)
                        values (:id, :assignment, :key, 'application/pdf', 1, 'CLEAN', 'DONE')""")
                .param("id", attachment).param("assignment", assignmentId)
                .param("key", UUID.randomUUID().toString())
                .update();
        jdbc.sql("""
                        insert into content_chunks (user_id, assignment_id, attachment_id, source, page_number,
                                                    chunk_index, content_type, content, char_count)
                        select user_id, id, :attachment, 'ATTACHMENT', 1, 0, 'TEXT', :content, :chars
                        from assignments where id = :assignment""")
                .param("attachment", attachment).param("assignment", assignmentId)
                .param("content", content).param("chars", content.length())
                .update();
        return attachment;
    }

    private UUID seedStep(UUID assignmentId) {
        Roadmap roadmap = roadmaps.saveAndFlush(new Roadmap(assignmentId, "1.0", "Cảm nhận ca dao",
                "Biết nêu cảm nhận có dẫn chứng", 1));
        return steps.saveAndFlush(new RoadmapStep(roadmap.getId(), 1, "Tìm hình ảnh so sánh",
                "Nhận ra hình ảnh được dùng", "Gạch chân hình ảnh trong bài", "Hình ảnh nào gợi cho em suy nghĩ?",
                "Em đã chỉ ra hình ảnh chưa?")).getId();
    }
}
