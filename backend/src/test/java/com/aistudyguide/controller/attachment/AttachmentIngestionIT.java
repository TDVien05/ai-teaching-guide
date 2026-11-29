package com.aistudyguide.controller.attachment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aistudyguide.repo.attachment.AttachmentRepository;
import com.aistudyguide.services.storage.LocalFileStorageService;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;

/** Ingest WITHOUT OpenRouter: the text layer is still indexed, image pages ask for manual typing, nothing is invented. */
class AttachmentIngestionIT extends AttachmentTestSupport {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    LocalFileStorageService storage;

    @Autowired
    AttachmentRepository attachments;

    @Test
    void textPdfIsExtractedChunkedIndexedAndSearchable() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("pdf"));
        UUID id = createFileAssignment(session, "PDF");
        byte[] pdf = PdfFixtures.textPdf(List.of("Bai 3: Mot hinh chu nhat co chieu dai 8 cm va chieu rong 5 cm.",
                "Tinh chu vi va dien tich hinh chu nhat do."));

        upload(session, id, pdf, "Nguyen Van A - bai tap.pdf", "application/octet-stream")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.mediaType").value("application/pdf"))
                .andExpect(jsonPath("$.pageCount").value(1))
                .andExpect(jsonPath("$.extractionStatus").value("PENDING"))
                .andExpect(jsonPath("$.storageKey").doesNotExist());

        JsonNode view = awaitExtraction(session, id);
        assertThat(view.get("text").asText()).contains("chieu dai 8 cm").contains("dien tich");
        JsonNode file = view.get("attachments").get(0);
        assertThat(file.get("extractionStatus").asText()).isEqualTo("DONE");
        assertThat(file.get("pages").get(0).get("kind").asText()).isEqualTo("TEXT");
        assertThat(file.get("pages").get(0).get("textMethod").asText()).isEqualTo("TEXT_LAYER");
        assertThat(file.get("chunks").asLong()).isPositive();
        assertThat(file.get("chunksEmbedded").asLong()).isZero(); // embedding is not configured

        // The original file name is not stored anywhere
        assertThat(jdbc.sql("select count(*) from attachments a where a.assignment_id = ? and a::text like '%Nguyen%'")
                .param(id).query(Long.class).single()).isZero();

        // Keyword search over file chunks: accent-insensitive + prefix
        mvc.perform(get("/api/v1/search").param("q", "diện tích chữ nhật").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("KEYWORD_ONLY"))
                .andExpect(jsonPath("$.hits[0].assignmentId").value(id.toString()))
                .andExpect(jsonPath("$.hits[0].source").value("ATTACHMENT"))
                .andExpect(jsonPath("$.hits[0].pageNumber").value(1))
                .andExpect(jsonPath("$.hits[0].matchedBy[0]").value("KEYWORD"));
        mvc.perform(get("/api/v1/search").param("q", "chieu").session(session))
                .andExpect(jsonPath("$.hits.length()").value(1));
    }

    @Test
    void confirmedPromptIsIndexedAndSearchIsAccentInsensitive() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("fts"));
        UUID id = createTextAssignment(session, "Phân tích biện pháp so sánh trong bài ca dao đã học.");
        // Not confirmed yet -> no PROMPT chunk
        mvc.perform(get("/api/v1/search").param("q", "bien phap").session(session))
                .andExpect(jsonPath("$.hits.length()").value(0));

        mvc.perform(patch("/api/v1/assignments/{id}/prompt", id).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("promptText", "Phân tích biện pháp so sánh trong bài ca dao đã học."))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/search").param("q", "bien phap so sanh").session(session))
                .andExpect(jsonPath("$.hits[0].assignmentId").value(id.toString()))
                .andExpect(jsonPath("$.hits[0].source").value("PROMPT"))
                .andExpect(jsonPath("$.hits[0].snippet").value(org.hamcrest.Matchers.containsString("biện pháp")));

        // Other users cannot find it
        MockHttpSession other = registerAndLogin(uniqueUsername("fts2"));
        mvc.perform(get("/api/v1/search").param("q", "bien phap").session(other))
                .andExpect(jsonPath("$.hits.length()").value(0));
    }

    @Test
    void scannedPdfAndPhotoNeedManualInputWithoutVision() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("scan"));
        UUID pdfAssignment = createFileAssignment(session, "PDF");
        upload(session, pdfAssignment, PdfFixtures.scannedPdf(), "scan.pdf", "application/pdf")
                .andExpect(status().isAccepted());
        JsonNode view = awaitExtraction(session, pdfAssignment);
        JsonNode file = view.get("attachments").get(0);
        assertThat(file.get("extractionStatus").asText()).isEqualTo("NEEDS_MANUAL_INPUT");
        assertThat(file.get("pages").get(0).get("kind").asText()).isEqualTo("SCANNED");
        assertThat(view.get("text").isNull()).isTrue(); // no invented assignment text
        assertThat(view.get("warnings").toString()).contains("chưa được cấu hình");

        UUID imageAssignment = createFileAssignment(session, "IMAGE");
        upload(session, imageAssignment, PdfFixtures.pngImage(), "anh.png", "image/png")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.mediaType").value("image/png"));
        JsonNode imageView = awaitExtraction(session, imageAssignment);
        assertThat(imageView.get("attachments").get(0).get("extractionStatus").asText()).isEqualTo("NEEDS_MANUAL_INPUT");
        assertThat(imageView.get("attachments").get(0).get("pages").get(0).get("kind").asText()).isEqualTo("IMAGE");

        // The student can type the assignment and then confirm it
        mvc.perform(patch("/api/v1/assignments/{id}/prompt", imageAssignment).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"promptText\":\"Cau 3: Giai phuong trinh x + 2 = 5\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void rejectsUnsafeOrUnsupportedFiles() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("bad"));
        UUID id = createFileAssignment(session, "PDF");

        upload(session, id, "day khong phai la anh, chi la van ban".getBytes(StandardCharsets.UTF_8),
                "fake.png", "image/png")
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_FILE_TYPE"));

        upload(session, id, PdfFixtures.javascriptPdf(), "js.pdf", "application/pdf")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FILE_REJECTED"));

        byte[] eicar = ("%PDF-1.4\nX5O!P%@AP[4\\PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*\n")
                .getBytes(StandardCharsets.ISO_8859_1);
        upload(session, id, eicar, "eicar.pdf", "application/pdf")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FILE_REJECTED"));

        upload(session, id, "%PDF-1.7 hong hoan toan va khong co xref".getBytes(StandardCharsets.ISO_8859_1),
                "broken.pdf", "application/pdf")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FILE_CORRUPTED"));

        // Text-based assignments do not accept files
        UUID textAssignment = createTextAssignment(session, "De go tay");
        upload(session, textAssignment, PdfFixtures.textPdf(List.of("abc")), "a.pdf", "application/pdf")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INPUT_TYPE_MISMATCH"));

        assertThat(attachments.findByAssignmentIdOrderByCreatedAtAsc(id)).isEmpty();
    }

    @Test
    void uploadsAreOwnerScopedAndFilesAreDeletedWithAssignment() throws Exception {
        MockHttpSession owner = registerAndLogin(uniqueUsername("own"));
        MockHttpSession intruder = registerAndLogin(uniqueUsername("intr"));
        UUID id = createFileAssignment(owner, "PDF");
        byte[] pdf = PdfFixtures.textPdf(List.of("Noi dung de bai rieng cua chu so huu de kiem tra quyen."));

        upload(intruder, id, pdf, "x.pdf", "application/pdf").andExpect(status().isNotFound());
        upload(owner, id, pdf, "x.pdf", "application/pdf").andExpect(status().isAccepted());
        awaitExtraction(owner, id);

        mvc.perform(get("/api/v1/assignments/{id}/attachments", id).session(intruder)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/assignments/{id}/extraction", id).session(intruder)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/search").param("q", "chu so huu").session(intruder))
                .andExpect(jsonPath("$.hits.length()").value(0));

        String key = attachments.findByAssignmentIdOrderByCreatedAtAsc(id).get(0).getStorageKey();
        assertThat(storage.exists(key)).isTrue();

        mvc.perform(delete("/api/v1/assignments/{id}", id).with(csrf()).session(owner)).andExpect(status().isNoContent());
        assertThat(storage.exists(key)).isFalse();
        assertThat(jdbc.sql("select count(*) from content_chunks where assignment_id = ?").param(id)
                .query(Long.class).single()).isZero();
    }

    @Test
    void deletingAttachmentRecomputesDraftAndLimitsAreEnforced() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("lim"));
        UUID id = createFileAssignment(session, "PDF");
        upload(session, id, PdfFixtures.textPdf(List.of("Phan mot cua de bai: cau a va cau b can lam.")), "1.pdf",
                "application/pdf").andExpect(status().isAccepted());
        upload(session, id, PdfFixtures.textPdf(List.of("Phan hai cua de bai: cau c va cau d can lam.")), "2.pdf",
                "application/pdf").andExpect(status().isAccepted());
        JsonNode view = awaitExtraction(session, id);
        assertThat(view.get("text").asText()).contains("Phan mot").contains("Phan hai");

        String firstId = view.get("attachments").get(0).get("id").asText();
        mvc.perform(delete("/api/v1/assignments/{a}/attachments/{f}", id, firstId).with(csrf()).session(session))
                .andExpect(status().isNoContent());
        JsonNode after = awaitExtraction(session, id);
        assertThat(after.get("text").asText()).doesNotContain("Phan mot").contains("Phan hai");

        // No more files can be added after the prompt is confirmed
        mvc.perform(patch("/api/v1/assignments/{id}/prompt", id).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("promptText", after.get("text").asText()))))
                .andExpect(status().isOk());
        upload(session, id, PdfFixtures.textPdf(List.of("Them tep sau khi xac nhan de bai.")), "3.pdf",
                "application/pdf")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSIGNMENT_NOT_DRAFT"));
    }
}
