package com.aistudyguide.controller.attachment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aistudyguide.services.llm.FakeOpenRouter;
import com.aistudyguide.services.retrieval.EmbeddingService;
import com.aistudyguide.services.retrieval.SearchService;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Full flow with a fake OpenRouter (real HTTP): scanned PDF -> vision transcribes it; PDF with figures -> vision describes
 * them; chunks -> embeddings -> pgvector (HNSW) -> hybrid search. Mocks exist only in tests.
 */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class VisionEmbeddingIngestionIT extends AttachmentTestSupport {

    static final FakeOpenRouter FAKE;

    static {
        try {
            FAKE = new FakeOpenRouter();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void openRouter(DynamicPropertyRegistry registry) {
        registry.add("app.llm.base-url", FAKE::baseUrl);
        registry.add("app.llm.api-key", () -> FakeOpenRouter.API_KEY);
        registry.add("app.llm.model", () -> FakeOpenRouter.VISION_MODEL);
        registry.add("app.embedding.model", () -> FakeOpenRouter.EMBEDDING_MODEL);
    }

    @AfterAll
    static void stop() {
        FAKE.close();
    }

    @Autowired
    JdbcClient jdbc;

    @Autowired
    EmbeddingService embeddings;

    @Autowired
    SearchService search;

    @Test
    void scannedAndFigurePdfsAreReadByVisionEmbeddedAndSearchable() throws Exception {
        String username = uniqueUsername("vis");
        MockHttpSession session = registerAndLogin(username);
        UUID id = createFileAssignment(session, "PDF");
        int requestsBefore = FAKE.requests().size();

        upload(session, id, PdfFixtures.scannedPdf(), "scan.pdf", "application/pdf").andExpect(status().isAccepted());
        upload(session, id, PdfFixtures.mixedPdf(), "hinh.pdf", "application/pdf").andExpect(status().isAccepted());
        JsonNode view = awaitExtraction(session, id);

        JsonNode scanned = view.get("attachments").get(0);
        JsonNode mixed = view.get("attachments").get(1);
        assertThat(scanned.get("extractionStatus").asText()).isEqualTo("DONE");
        assertThat(scanned.get("pages").get(0).get("kind").asText()).isEqualTo("SCANNED");
        assertThat(scanned.get("pages").get(0).get("textMethod").asText()).isEqualTo("VISION");
        assertThat(mixed.get("pages").get(0).get("kind").asText()).isEqualTo("MIXED");
        assertThat(mixed.get("pages").get(0).get("textMethod").asText()).isEqualTo("TEXT_LAYER");
        assertThat(mixed.get("pages").get(0).get("hasFigures").asBoolean()).isTrue();

        // The draft contains the text from the scanned page + the text layer + figure descriptions, for the student to check
        String draft = view.get("text").asText();
        assertThat(draft).contains(FakeOpenRouter.TRANSCRIBED)
                .contains("Cho tam giac ABC vuong tai A")
                .contains("[Mô tả hình – trang 1]")
                .contains(FakeOpenRouter.FIGURE);

        // Embedding runs in the background -> wait until every chunk has a vector
        long deadline = System.currentTimeMillis() + 30_000;
        while (embeddedCount(id) < chunkCount(id)) {
            embeddings.backfill();
            if (System.currentTimeMillis() > deadline) {
                throw new AssertionError("chunks were not embedded");
            }
            Thread.sleep(200);
        }
        assertThat(chunkCount(id)).isGreaterThanOrEqualTo(3); // scanned page text, figure page text, figure description
        assertThat(jdbc.sql("select count(*) from content_chunks where assignment_id = ? and content_type = 'FIGURE'")
                .param(id).query(Long.class).single()).isPositive();
        assertThat(jdbc.sql("select distinct embedding_dimensions from content_chunks where assignment_id = ?")
                .param(id).query(Integer.class).list()).containsExactly(FakeOpenRouter.DIMENSIONS);
        assertThat(jdbc.sql("select count(*) from pg_indexes where indexname = ?")
                .param("ix_content_chunks_embedding_d" + FakeOpenRouter.DIMENSIONS).query(Long.class).single()).isEqualTo(1);

        // Hybrid search: the figure description is found both by keyword and by meaning
        mvc.perform(get("/api/v1/search").param("q", "tam giác vuông cạnh AB").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("HYBRID"))
                .andExpect(jsonPath("$.hits[0].assignmentId").value(id.toString()));
        UUID userId = jdbc.sql("select id from users where username = ?").param(username).query(UUID.class).single();
        List<SearchService.ScoredChunk> context = search.retrieveContext(userId, id, "canh AB AC tam giac vuong", 3);
        assertThat(context).isNotEmpty();
        assertThat(context.stream().anyMatch(c -> c.matchedBy().contains(SearchService.MatchType.SEMANTIC))).isTrue();
        assertThat(context.stream().anyMatch(c -> c.chunk().content().contains("canh AB ghi 3 cm"))).isTrue();

        // Usage metadata is recorded (no content)
        assertThat(jdbc.sql("select count(*) from llm_usage where assignment_id = ? and task = 'EXTRACTION' and outcome = 'OK'")
                .param(id).query(Long.class).single()).isEqualTo(2);
        assertThat(jdbc.sql("select count(*) from llm_usage where task = 'EMBEDDING' and outcome = 'OK'")
                .query(Long.class).single()).isPositive();

        // Requests to the provider: key in the header, fixed model, data_collection=deny, no student PII
        List<FakeOpenRouter.Recorded> all = FAKE.requests();
        List<FakeOpenRouter.Recorded> chats = all.subList(requestsBefore, all.size()).stream()
                .filter(r -> r.path().endsWith("/chat/completions")).toList();
        assertThat(chats).hasSize(2);
        for (FakeOpenRouter.Recorded r : chats) {
            assertThat(r.authorization()).isEqualTo("Bearer " + FakeOpenRouter.API_KEY);
            assertThat(r.body().get("model").asText()).isEqualTo(FakeOpenRouter.VISION_MODEL);
            assertThat(r.body().path("provider").path("data_collection").asText()).isEqualTo("deny");
            assertThat(r.body().toString()).doesNotContain(username).doesNotContain("Mèo Con");
            assertThat(r.body().toString()).contains("data:image/png;base64,");
        }
        FakeOpenRouter.Recorded embedding = FAKE.requests().stream()
                .filter(r -> r.path().endsWith("/embeddings")).findFirst().orElseThrow();
        assertThat(embedding.body().get("model").asText()).isEqualTo(FakeOpenRouter.EMBEDDING_MODEL);
        assertThat(embedding.body().has("dimensions")).isFalse();
    }

    @Test
    void imageUploadIsTranscribedByVision() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("img"));
        UUID id = createFileAssignment(session, "IMAGE");
        upload(session, id, PdfFixtures.pngImage(), "photo.png", "image/png").andExpect(status().isAccepted());
        JsonNode view = awaitExtraction(session, id);
        assertThat(view.get("attachments").get(0).get("extractionStatus").asText()).isEqualTo("DONE");
        assertThat(view.get("attachments").get(0).get("pages").get(0).get("kind").asText()).isEqualTo("IMAGE");
        assertThat(view.get("text").asText()).contains(FakeOpenRouter.TRANSCRIBED);
    }

    private long chunkCount(UUID assignmentId) {
        return jdbc.sql("select count(*) from content_chunks where assignment_id = ?").param(assignmentId)
                .query(Long.class).single();
    }

    private long embeddedCount(UUID assignmentId) {
        return jdbc.sql("select count(embedding) from content_chunks where assignment_id = ?").param(assignmentId)
                .query(Long.class).single();
    }
}
