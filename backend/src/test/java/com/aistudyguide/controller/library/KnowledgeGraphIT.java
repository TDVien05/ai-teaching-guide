package com.aistudyguide.controller.library;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aistudyguide.IntegrationTestBase;
import com.aistudyguide.repo.knowledge.KnowledgeGraphStore;
import com.aistudyguide.repo.knowledge.LibraryPageRepository;
import com.aistudyguide.services.auth.AdminSeedProperties;
import com.aistudyguide.services.auth.AdminSeeder;
import com.aistudyguide.repo.auth.UserRepository;
import com.aistudyguide.services.knowledge.KnowledgeIngestService;
import com.aistudyguide.services.llm.FakeOpenRouter;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

/**
 * Upload -> AI page reading (fake provider over real HTTP) -> verified extraction -> a real Neo4j.
 * The sample book is self-written and has an answer guide that must never reach the graph.
 */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class KnowledgeGraphIT extends IntegrationTestBase {

    private static final String PASSWORD = "mat-khau-quan-tri-thu";
    private static final String SECRET_ANSWER = "Đáp án là róc rách và xào xạc";
    private static final List<String> PAGES = List.of(
            "# BÀI 1: KHU VƯỜN NHỎ\n## BÀI TẬP\n### I. ĐỌC\n#### CÂY KHẾ SAU NHÀ\nSau nhà em có một cây khế.",
            "1. Tìm hai từ láy trong văn bản.\na. Từ thứ nhất.\nb. Từ thứ hai.",
            "## HƯỚNG DẪN LÀM BÀI TẬP\n1. " + SECRET_ANSWER + ".");
    // The reply also tries to smuggle the answer in; it is not on any exercise page, so it must be dropped.
    private static final String EXTRACTION = """
            {"texts":[{"key":"t1","title":"CÂY KHẾ SAU NHÀ","author":null,"genre":"Khác","page":1,
                       "quote":"Sau nhà em có một cây khế."}],
             "exercises":[
               {"section":"DOC","number":1,"page":2,"quote":"Tìm hai từ láy trong văn bản.",
                "skills":["WORD_STRUCTURE"],"about_texts":["t1"],"concepts":["từ láy"]},
               {"section":"DOC","number":2,"page":3,"quote":"%s","skills":[],"concepts":["%s"]}]}
            """.formatted(SECRET_ANSWER, SECRET_ANSWER);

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
        registry.add("app.llm.max-requests-per-user-per-day", () -> 1);
        registry.add("app.knowledge.neo4j-uri",
                () -> "bolt://" + NEO4J.getHost() + ":" + NEO4J.getMappedPort(7687));
        registry.add("app.knowledge.neo4j-password", () -> "test-password-123");
    }

    @Autowired private UserRepository users;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private KnowledgeGraphStore graph;
    @Autowired private LibraryPageRepository libraryPages;
    @Autowired private KnowledgeIngestService ingest;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void anUploadGoesIntoTheGraphWithoutTheAnswerGuideAndDeletingRemovesIt() throws Exception {
        FAKE.book(PAGES, EXTRACTION);
        MockHttpSession admin = adminSession();

        UUID id = upload(admin);
        JsonNode done = await(admin, id);

        assertThat(done.get("status").asText()).as(done.toString()).isEqualTo("READY");
        assertThat(done.get("stepsDone").asInt()).isEqualTo(done.get("steps").size());
        assertThat(done.get("pagesRead").asInt()).isEqualTo(3);
        assertThat(done.get("graph").get("exercises").asInt()).isEqualTo(1);
        assertThat(done.get("graph").get("dropped").asInt()).isPositive();
        assertThat(graph.countNodes(id)).containsEntry("Lesson", 1L).containsEntry("Exercise", 1L)
                .containsEntry("Text", 1L).containsEntry("Document", 1L);
        assertThat(graph.allStrings()).contains("Tìm hai từ láy trong văn bản.")
                .noneMatch(value -> value.contains("róc rách"));
        // Four AI calls although the daily student quota is 1: graph calls are counted separately.
        assertThat(jdbc.queryForObject("select count(*) from llm_usage where task = 'KNOWLEDGE' and outcome = 'OK'",
                Integer.class)).isGreaterThanOrEqualTo(4);

        mvc.perform(delete("/api/v1/admin/documents/" + id).with(csrf()).session(admin))
                .andExpect(status().isNoContent());
        assertThat(graph.countNodes(id)).isEmpty();
        assertThat(libraryPages.findByDocumentIdOrderByPageNumber(id)).isEmpty();
    }

    @Test
    void aFailedJobKeepsTheFileAndRetryOnlyReadsTheMissingPages() throws Exception {
        FAKE.book(PAGES, EXTRACTION);
        FAKE.failBookPageAfter(1, 402);
        MockHttpSession admin = adminSession();

        UUID id = upload(admin);
        JsonNode failed = await(admin, id);

        assertThat(failed.get("status").asText()).isEqualTo("FAILED");
        assertThat(failed.get("currentStep").asText()).isEqualTo("TRANSCRIBE");
        assertThat(failed.get("errorCode").asText()).isEqualTo("AI_INSUFFICIENT_CREDITS");
        assertThat(failed.get("pagesRead").asInt()).isEqualTo(1);
        assertThat(failed.get("pageCount").asInt()).as("the file stays stored").isEqualTo(3);
        assertThat(failed.get("canBuildGraph").asBoolean()).isTrue();

        FAKE.book(PAGES.subList(1, 3), EXTRACTION);
        int before = FAKE.requests().size();
        mvc.perform(post("/api/v1/admin/documents/" + id + "/knowledge-graph").with(csrf()).session(admin))
                .andExpect(status().isAccepted());
        assertThat(await(admin, id).get("status").asText()).isEqualTo("READY");
        // Two pages and one lesson: the first page was not paid for again.
        assertThat(FAKE.requests().subList(before, FAKE.requests().size()))
                .filteredOn(r -> r.path().endsWith("/chat/completions")).hasSize(3);

        mvc.perform(post("/api/v1/admin/documents/" + id + "/knowledge-graph").with(csrf()).session(admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("GRAPH_NOT_ALLOWED"));
    }

    @Test
    void anInterruptedJobResumesAndADocumentWithoutLessonsSaysSo() throws Exception {
        FAKE.book(List.of("Một trang không có tiêu đề bài học.", "Trang hai.", "Trang ba."), EXTRACTION);
        MockHttpSession admin = adminSession();
        UUID id = upload(admin);
        JsonNode none = await(admin, id);
        assertThat(none.get("status").asText()).isEqualTo("FAILED");
        assertThat(none.get("errorCode").asText()).isEqualTo("NO_LESSON_FOUND");

        // As after a restart: the database still says the job is running and some pages are saved.
        jdbc.update("delete from library_pages where document_id = ?", id);
        jdbc.update("update library_documents set graph_status = 'PROCESSING' where id = ?", id);
        FAKE.book(PAGES, EXTRACTION);
        ingest.resume();
        assertThat(await(admin, id).get("status").asText()).isEqualTo("READY");
    }

    private MockHttpSession adminSession() throws Exception {
        String username = uniqueUsername("admin");
        new AdminSeeder(users, passwordEncoder, new AdminSeedProperties(username, PASSWORD)).run(null);
        return (MockHttpSession) mvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

    private UUID upload(MockHttpSession admin) throws Exception {
        try (PDDocument pdf = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int i = 0; i < PAGES.size(); i++) {
                pdf.addPage(new PDPage());
            }
            pdf.save(out);
            return UUID.fromString(body(mvc.perform(multipart("/api/v1/admin/documents")
                            .file(new MockMultipartFile("file", "sach.pdf", "application/pdf", out.toByteArray()))
                            .param("title", "Sách thử").param("grade", "6").with(csrf()).session(admin))
                    .andExpect(status().isAccepted()).andReturn()).get("id").asText());
        }
    }

    /** Waits until neither the upload nor the graph job is running. A stored document is about to be queued. */
    private JsonNode await(MockHttpSession admin, UUID id) throws Exception {
        long deadline = System.currentTimeMillis() + 60_000;
        while (System.currentTimeMillis() < deadline) {
            for (JsonNode d : body(mvc.perform(get("/api/v1/admin/documents").session(admin)).andReturn())) {
                String state = d.get("status").asText();
                if (d.get("id").asText().equals(id.toString()) && (state.equals("READY") || state.equals("FAILED"))) {
                    return d;
                }
            }
            Thread.sleep(100);
        }
        throw new AssertionError("knowledge graph did not finish: " + id);
    }
}
