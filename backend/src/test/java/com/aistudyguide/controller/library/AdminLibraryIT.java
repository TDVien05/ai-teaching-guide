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
import com.aistudyguide.controller.attachment.PdfFixtures;
import com.aistudyguide.entity.auth.User;
import com.aistudyguide.entity.library.GraphStep;
import com.aistudyguide.entity.library.LibraryDocument;
import com.aistudyguide.entity.library.UploadStep;
import com.aistudyguide.services.library.LibraryUploadProcessor;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.jdbc.core.JdbcTemplate;
import com.aistudyguide.repo.auth.UserRepository;
import com.aistudyguide.repo.library.LibraryDocumentRepository;
import com.aistudyguide.services.attachment.AttachmentMaintenance;
import com.aistudyguide.services.auth.AdminSeedProperties;
import com.aistudyguide.services.auth.AdminSeeder;
import com.aistudyguide.services.storage.LocalFileStorageService;
import com.aistudyguide.services.storage.UploadProperties;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;

class AdminLibraryIT extends IntegrationTestBase {

    private static final String PASSWORD = "mat-khau-quan-tri-thu";

    @Autowired private UserRepository users;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private LibraryDocumentRepository documents;
    @Autowired private AttachmentMaintenance maintenance;
    @Autowired private LocalFileStorageService storage;
    @Autowired private UploadProperties uploadProperties;
    @Autowired private LibraryUploadProcessor processor;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void seedingCreatesOneAdminAndNeverResetsIt() {
        String username = uniqueUsername("admin");
        seed(username, PASSWORD);
        String firstHash = users.findByUsernameIgnoreCase(username).orElseThrow().getPasswordHash();
        seed(username, "another-long-password");

        User admin = users.findByUsernameIgnoreCase(username).orElseThrow();
        assertThat(admin.getRole()).isEqualTo(User.Role.ADMIN);
        assertThat(admin.getGrade()).isNull();
        assertThat(admin.getPasswordHash()).isEqualTo(firstHash);
    }

    @Test
    void seedingNeverPromotesAStudentAndSkipsWeakOrMissingValues() throws Exception {
        String student = uniqueUsername("hs");
        registerAndLogin(student);
        seed(student, PASSWORD);
        assertThat(users.findByUsernameIgnoreCase(student).orElseThrow().getRole()).isEqualTo(User.Role.STUDENT);

        String weak = uniqueUsername("weak");
        seed(weak, "short");
        seed(weak, "");
        assertThat(users.findByUsernameIgnoreCase(weak)).isEmpty();
    }

    @Test
    void studentsAndAnonymousUsersCannotUseTheLibrary() throws Exception {
        MockHttpSession student = registerAndLogin(uniqueUsername("hs"));
        mvc.perform(get("/api/v1/admin/documents")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/documents").session(student)).andExpect(status().isForbidden());
        upload(student, "Sách thử", 6, samplePdf()).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/admin/documents/" + UUID.randomUUID()).with(csrf()).session(student))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminHasNoAccessToTheStudentWorkspace() throws Exception {
        MockHttpSession admin = adminSession();
        mvc.perform(get("/api/v1/me").session(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN")).andExpect(jsonPath("$.grade").isEmpty());
        mvc.perform(get("/api/v1/assignments").session(admin)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/me/statistics").session(admin)).andExpect(status().isForbidden());
    }

    @Test
    void adminUploadsListsAndDeletesADocument() throws Exception {
        MockHttpSession admin = adminSession();
        UUID id = UUID.fromString(body(upload(admin, "  Ca dao quê hương  ", 6, samplePdf())
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.title").value("Ca dao quê hương"))
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andExpect(jsonPath("$.stepsDone").value(1))
                .andExpect(jsonPath("$.steps.length()").value(UploadStep.values().length + GraphStep.values().length))
                .andExpect(jsonPath("$.currentStep").value("CHECK_TYPE"))
                .andExpect(jsonPath("$.storageKey").doesNotExist())
                .andReturn()).get("id").asText());
        JsonNode done = awaitProcessing(admin, id);
        // No Neo4j here: the file is stored and the document says why it has no graph.
        assertThat(done.get("status").asText()).isEqualTo("STORED");
        assertThat(done.get("stepsDone").asInt()).isEqualTo(UploadStep.values().length);
        assertThat(done.get("errorCode").asText()).isEqualTo("KNOWLEDGE_GRAPH_NOT_CONFIGURED");
        assertThat(done.get("currentStep").isNull()).isTrue();
        assertThat(done.get("pageCount").asInt()).isEqualTo(1);
        LibraryDocument saved = documents.findById(id).orElseThrow();
        assertThat(storage.exists(saved.getStorageKey())).isTrue();

        mvc.perform(get("/api/v1/admin/documents").session(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(id)).exists());

        mvc.perform(delete("/api/v1/admin/documents/" + id).with(csrf()).session(admin))
                .andExpect(status().isNoContent());
        assertThat(documents.findById(id)).isEmpty();
        assertThat(storage.exists(saved.getStorageKey())).isFalse();
        mvc.perform(delete("/api/v1/admin/documents/" + id).with(csrf()).session(admin))
                .andExpect(status().isNotFound());
    }

    @Test
    void uploadValidatesInputAndFileType() throws Exception {
        MockHttpSession admin = adminSession();
        upload(admin, " ", 6, samplePdf()).andExpect(status().isBadRequest());
        upload(admin, "Sách", 5, samplePdf()).andExpect(status().isBadRequest());
        upload(admin, "Sách", 6, new byte[0]).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMPTY_FILE"));
    }

    @Test
    void failedProcessingShowsTheStepAndStoresNothing() throws Exception {
        MockHttpSession admin = adminSession();
        assertFailsAt(admin, "not a pdf".getBytes(), "CHECK_TYPE", "UNSUPPORTED_FILE_TYPE", 1);
        // The script sits in a compressed object, so only the PDF parser finds it, not the raw byte scan.
        assertFailsAt(admin, PdfFixtures.javascriptPdf(), "CHECK_PDF", "FILE_REJECTED", 3);
        assertFailsAt(admin, "%PDF-1.7 broken".getBytes(), "CHECK_PDF", "FILE_CORRUPTED", 3);
    }

    @Test
    void interruptedJobsAreMarkedFailedAndRunningOnesCannotBeDeleted() throws Exception {
        MockHttpSession admin = adminSession();
        UUID running = documents.saveAndFlush(new LibraryDocument("Đang chạy", 6, 10, null)).getId();
        mvc.perform(delete("/api/v1/admin/documents/" + running).with(csrf()).session(admin))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("UPLOAD_IN_PROGRESS"));

        processor.failStaleJobs();
        assertThat(documents.findById(running).orElseThrow().getStatus()).isEqualTo(LibraryDocument.Status.PROCESSING);

        jdbc.update("update library_documents set updated_at = now() - interval '1 hour' where id = ?", running);
        processor.failStaleJobs();
        LibraryDocument interrupted = documents.findById(running).orElseThrow();
        assertThat(interrupted.getStatus()).isEqualTo(LibraryDocument.Status.FAILED);
        assertThat(interrupted.getErrorCode()).isEqualTo("UPLOAD_INTERRUPTED");
        mvc.perform(delete("/api/v1/admin/documents/" + running).with(csrf()).session(admin))
                .andExpect(status().isNoContent());
    }

    @Test
    void orphanCleanupKeepsLibraryFiles() throws Exception {
        MockHttpSession admin = adminSession();
        UUID id = uploadAndAwait(admin, samplePdf());
        String kept = documents.findById(id).orElseThrow().getStorageKey();
        String orphan = storage.store(new byte[] {1, 2, 3});
        for (String key : new String[] {kept, orphan}) {
            Path file = Path.of(uploadProperties.dir(), key.substring(0, 2), key);
            Files.setLastModifiedTime(file, FileTime.from(Instant.now().minus(Duration.ofDays(30))));
        }

        maintenance.cleanupFiles();

        assertThat(storage.exists(orphan)).isFalse();
        assertThat(storage.exists(kept)).isTrue();
    }

    private UUID uploadAndAwait(MockHttpSession admin, byte[] content) throws Exception {
        UUID id = UUID.fromString(body(upload(admin, "Tài liệu thử", 7, content)
                .andExpect(status().isAccepted()).andReturn()).get("id").asText());
        awaitProcessing(admin, id);
        return id;
    }

    private JsonNode awaitProcessing(MockHttpSession admin, UUID id) throws Exception {
        for (int attempt = 0; attempt < 200; attempt++) {
            for (JsonNode d : body(mvc.perform(get("/api/v1/admin/documents").session(admin)).andReturn())) {
                if (d.get("id").asText().equals(id.toString()) && !d.get("status").asText().equals("PROCESSING")) {
                    return d;
                }
            }
            Thread.sleep(50);
        }
        throw new AssertionError("processing did not finish: " + id);
    }

    private void assertFailsAt(MockHttpSession admin, byte[] content, String step, String code, int stepsDone)
            throws Exception {
        UUID id = uploadAndAwait(admin, content);
        LibraryDocument failed = documents.findById(id).orElseThrow();
        assertThat(failed.getStatus()).isEqualTo(LibraryDocument.Status.FAILED);
        assertThat(failed.getCurrentStep()).isEqualTo(UploadStep.valueOf(step));
        assertThat(failed.getStepsDone()).isEqualTo(stepsDone);
        assertThat(failed.getErrorCode()).isEqualTo(code);
        assertThat(failed.getErrorMessage()).isNotBlank();
        assertThat(failed.getStorageKey()).isNull();
    }

    private static byte[] samplePdf() throws Exception {
        return PdfFixtures.textPdf(java.util.List.of("Than em nhu tam lua dao"));
    }

    private void seed(String username, String password) {
        new AdminSeeder(users, passwordEncoder, new AdminSeedProperties(username, password)).run(null);
    }

    private MockHttpSession adminSession() throws Exception {
        String username = uniqueUsername("admin");
        seed(username, PASSWORD);
        return (MockHttpSession) mvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

    private ResultActions upload(MockHttpSession session, String title, int grade, byte[] content) throws Exception {
        return mvc.perform(multipart("/api/v1/admin/documents")
                .file(new MockMultipartFile("file", "sach.pdf", "application/pdf", content))
                .param("title", title).param("grade", String.valueOf(grade))
                .with(csrf()).session(session));
    }
}
