package com.aistudyguide.controller.classwork;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aistudyguide.IntegrationTestBase;
import com.aistudyguide.repo.auth.UserRepository;
import com.aistudyguide.services.auth.AdminSeedProperties;
import com.aistudyguide.services.auth.AdminSeeder;
import com.aistudyguide.services.auth.TeacherSeedProperties;
import com.aistudyguide.services.auth.TeacherSeeder;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;

class ClassworkIT extends IntegrationTestBase {

    private static final String PASSWORD = "mat-khau-giang-vien-thu";
    private static final String CONTENT = "Đọc bài ca dao sau và nêu cảm nhận của em:\nCông cha như núi Thái Sơn.";

    @Autowired private UserRepository users;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbc;

    private record Room(MockHttpSession teacher, String classId, String code) {
    }

    @Test
    void studentSeesWorkSubmitsAndTheTeacherReadsTheLatestText() throws Exception {
        Room room = room();
        String id = create(room, "Cảm nhận ca dao", Instant.now().plus(1, ChronoUnit.DAYS))
                .get("id").asText();
        MockHttpSession student = member(room);

        mvc.perform(get("/api/v1/classwork").session(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Cảm nhận ca dao"))
                .andExpect(jsonPath("$[0].submittedAt").isEmpty());
        mvc.perform(get("/api/v1/classwork/" + id).session(student))
                .andExpect(jsonPath("$.content").value(CONTENT))
                .andExpect(jsonPath("$.submission").isEmpty());

        submit(student, id, "Bài làm lần một của em.").andExpect(status().isOk());
        submit(student, id, "Bài làm lần hai của em.").andExpect(status().isOk())
                .andExpect(jsonPath("$.submission").value("Bài làm lần hai của em."));

        JsonNode submissions = body(mvc.perform(get(url(room) + "/" + id + "/submissions").session(room.teacher()))
                .andExpect(status().isOk()).andReturn());
        assertThat(submissions).hasSize(1);
        assertThat(submissions.get(0).size()).isEqualTo(3);
        assertThat(submissions.get(0).get("content").asText()).isEqualTo("Bài làm lần hai của em.");
        mvc.perform(get(url(room)).session(room.teacher()))
                .andExpect(jsonPath("$[0].submissionCount").value(1));
    }

    @Test
    void submittingAfterTheDeadlineIsRefusedAndKeepsTheEarlierText() throws Exception {
        Room room = room();
        String id = create(room, "Có hạn nộp", Instant.now().plus(1, ChronoUnit.DAYS)).get("id").asText();
        MockHttpSession student = member(room);
        submit(student, id, "Nộp đúng hạn.").andExpect(status().isOk());

        jdbc.update("update class_assignments set due_at = ? where id = ?",
                Timestamp.from(Instant.now().minusSeconds(60)), UUID.fromString(id));
        submit(student, id, "Nộp muộn.").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SUBMISSION_CLOSED"));
        mvc.perform(get("/api/v1/classwork/" + id).session(student))
                .andExpect(jsonPath("$.submission").value("Nộp đúng hạn."));

        postWork(room, "Hạn đã qua", Instant.now().minusSeconds(60))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("DUE_IN_PAST"));
        String noDeadline = create(room, "Không hạn", null).get("id").asText();
        submit(student, noDeadline, "Lúc nào cũng nộp được.").andExpect(status().isOk());
    }

    @Test
    void onlyCurrentMembersAndTheOwningTeacherHaveAccess() throws Exception {
        Room room = room();
        String id = create(room, "Bài của lớp", null).get("id").asText();
        MockHttpSession student = member(room);
        submit(student, id, "Bài của em.").andExpect(status().isOk());

        MockHttpSession outsider = registerAndLogin(uniqueUsername("hs"));
        mvc.perform(get("/api/v1/classwork/" + id).session(outsider)).andExpect(status().isNotFound());
        submit(outsider, id, "Chen ngang").andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/classwork").session(outsider)).andExpect(jsonPath("$.length()").value(0));

        MockHttpSession other = teacherSession();
        mvc.perform(get(url(room)).session(other)).andExpect(status().isNotFound());
        mvc.perform(get(url(room) + "/" + id + "/submissions").session(other)).andExpect(status().isNotFound());
        mvc.perform(delete(url(room) + "/" + id).with(csrf()).session(other)).andExpect(status().isNotFound());
        mvc.perform(get(url(room)).session(student)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/classwork").session(room.teacher())).andExpect(status().isForbidden());

        // A student who leaves loses access and disappears from the teacher's list.
        mvc.perform(delete("/api/v1/classes/" + room.classId() + "/membership").with(csrf()).session(student))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/classwork/" + id).session(student)).andExpect(status().isNotFound());
        mvc.perform(get(url(room) + "/" + id + "/submissions").session(room.teacher()))
                .andExpect(jsonPath("$.length()").value(0));

        mvc.perform(delete(url(room) + "/" + id).with(csrf()).session(room.teacher()))
                .andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("select count(*) from class_submissions where assignment_id = ?",
                Integer.class, UUID.fromString(id))).isZero();
    }

    @Test
    void theTeacherSeesWhoHasAndHasNotSubmittedAndOnlyForCurrentMembers() throws Exception {
        Room room = room();
        String id = create(room, "Có hạn nộp", Instant.now().plus(1, ChronoUnit.DAYS)).get("id").asText();
        MockHttpSession done = member(room);
        MockHttpSession waiting = member(room);
        submit(done, id, "Bài của em.").andExpect(status().isOk());

        JsonNode rows = body(mvc.perform(get(url(room) + "/" + id + "/status").session(room.teacher()))
                .andExpect(status().isOk()).andReturn());
        assertThat(rows).hasSize(2);
        int submitted = 0;
        for (JsonNode row : rows) {
            // Only what the teacher may already see: membership id, display name, join date, submission.
            assertThat(row.size()).isEqualTo(5);
            if (!row.get("submittedAt").isNull()) {
                submitted++;
                assertThat(row.get("content").asText()).isEqualTo("Bài của em.");
            } else {
                assertThat(row.get("content").isNull()).isTrue();
            }
        }
        assertThat(submitted).isEqualTo(1);

        mvc.perform(get(url(room) + "/" + id + "/status").session(teacherSession())).andExpect(status().isNotFound());
        mvc.perform(get(url(room) + "/" + id + "/status").session(done)).andExpect(status().isForbidden());

        // A member who leaves is no longer listed.
        mvc.perform(delete("/api/v1/classes/" + room.classId() + "/membership").with(csrf()).session(waiting))
                .andExpect(status().isNoContent());
        mvc.perform(get(url(room) + "/" + id + "/status").session(room.teacher()))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void teacherReadsTextFromWordAndPdfAndImagesAreNeverInvented() throws Exception {
        MockHttpSession teacher = teacherSession();
        extract(teacher, "de.docx", docx("<w:p><w:pPr><w:tabs><w:tab w:val=\"left\" w:pos=\"720\"/></w:tabs></w:pPr>"
                + "<w:r><w:t>Câu 1: Đọc bài ca dao.</w:t></w:r></w:p>"
                + "<w:p><w:r><w:t>Câu 2: Nêu cảm nhận.</w:t></w:r></w:p>", ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("Câu 1: Đọc bài ca dao.\nCâu 2: Nêu cảm nhận."));
        extract(teacher, "de.pdf", PdfFixtures())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value(org.hamcrest.Matchers.containsString("tam lua dao")));
        // No AI configured in tests: nothing is made up for a picture.
        extract(teacher, "de.png", png()).andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value(""))
                .andExpect(jsonPath("$.warnings.length()").value(1));
    }

    @Test
    void unsafeOrUnsupportedFilesAreRefused() throws Exception {
        MockHttpSession teacher = teacherSession();
        extract(teacher, "a.txt", "chỉ là chữ thường thôi".getBytes(StandardCharsets.UTF_8))
                .andExpect(status().isUnsupportedMediaType());
        extract(teacher, "macro.docx", docx("<w:p/>", "word/vbaProject.bin"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("FILE_REJECTED"));
        extract(registerAndLogin(uniqueUsername("hs")), "de.docx", docx("<w:p/>", ""))
                .andExpect(status().isForbidden());
    }

    // T1-AC1: a full replacement with a new title, text and a future deadline; the teacher and the student see it.
    @Test
    void teacherEditsTitleTextAndDeadlineAndTheStudentSeesThem() throws Exception {
        Room room = room();
        String id = create(room, "Bản nháp", Instant.now().plus(1, ChronoUnit.DAYS)).get("id").asText();
        MockHttpSession student = member(room);
        Instant newDue = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

        putWork(room, id, "Cảm nhận ca dao đã sửa", "Đọc lại và nêu cảm nhận về công cha.", newDue)
                .andExpect(status().isNoContent());

        JsonNode row = workRow(room, id);
        assertThat(row.get("title").asText()).isEqualTo("Cảm nhận ca dao đã sửa");
        assertThat(row.get("content").asText()).isEqualTo("Đọc lại và nêu cảm nhận về công cha.");
        assertThat(Instant.parse(row.get("dueAt").asText())).isEqualTo(newDue);
        JsonNode detail = body(mvc.perform(get("/api/v1/classwork/" + id).session(student))
                .andExpect(status().isOk()).andReturn());
        assertThat(detail.get("title").asText()).isEqualTo("Cảm nhận ca dao đã sửa");
        assertThat(detail.get("content").asText()).isEqualTo("Đọc lại và nêu cảm nhận về công cha.");
        assertThat(Instant.parse(detail.get("dueAt").asText())).isEqualTo(newDue);
    }

    // T1-AC2: a passed deadline, read back from the list, can be kept while the title changes; it stays closed.
    @Test
    void editingTheTitleOfClosedWorkKeepsTheDeadlineAndTheClosure() throws Exception {
        Room room = room();
        String id = create(room, "Có hạn nộp", Instant.now().plus(1, ChronoUnit.DAYS)).get("id").asText();
        MockHttpSession student = member(room);
        closeInThePast(id);
        Instant closedAt = Instant.parse(workRow(room, id).get("dueAt").asText());

        putWork(room, id, "Đã đổi tên bài", CONTENT, closedAt).andExpect(status().isNoContent());

        JsonNode row = workRow(room, id);
        assertThat(row.get("title").asText()).isEqualTo("Đã đổi tên bài");
        assertThat(Instant.parse(row.get("dueAt").asText())).isEqualTo(closedAt);
        submit(student, id, "Nộp sau hạn.").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SUBMISSION_CLOSED"));
    }

    // T1-AC3: a changed deadline must be in the future; the refused edit leaves title, text and deadline alone.
    @Test
    void aChangedDeadlineMustBeInTheFutureAndARefusedEditChangesNothing() throws Exception {
        Room room = room();
        Instant due = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        String id = create(room, "Có hạn nộp", due).get("id").asText();

        putWork(room, id, "Đổi tên không được", "Nội dung bị đổi.", Instant.now().minusSeconds(60))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DUE_IN_PAST"));

        JsonNode row = workRow(room, id);
        assertThat(row.get("title").asText()).isEqualTo("Có hạn nộp");
        assertThat(row.get("content").asText()).isEqualTo(CONTENT);
        assertThat(Instant.parse(row.get("dueAt").asText())).isEqualTo(due);
    }

    // T1-AC4: extending a passed deadline reopens submission; removing it (dueAt omitted) does too, and the list shows null.
    @Test
    void extendingOrRemovingAPassedDeadlineReopensSubmission() throws Exception {
        Room room = room();
        String id = create(room, "Mở lại bài", Instant.now().plus(1, ChronoUnit.DAYS)).get("id").asText();
        MockHttpSession student = member(room);
        closeInThePast(id);
        submit(student, id, "Nộp sau hạn.").andExpect(status().isConflict());

        Instant extended = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        putWork(room, id, "Mở lại bài", CONTENT, extended).andExpect(status().isNoContent());
        submit(student, id, "Nộp sau khi gia hạn.").andExpect(status().isOk());

        closeInThePast(id);
        submit(student, id, "Nộp lại khi đã hết hạn.").andExpect(status().isConflict());
        putWork(room, id, "Mở lại bài", CONTENT, null).andExpect(status().isNoContent());
        submit(student, id, "Nộp khi không còn hạn.").andExpect(status().isOk());
        assertThat(workRow(room, id).get("dueAt").isNull()).isTrue();
    }

    // T1-AC5: shortening a deadline to an earlier future time is accepted and the list shows the new deadline.
    @Test
    void shorteningTheDeadlineToAnEarlierFutureTimeIsAccepted() throws Exception {
        Room room = room();
        String id = create(room, "Rút ngắn hạn", Instant.now().plus(5, ChronoUnit.DAYS)).get("id").asText();
        Instant shorter = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

        putWork(room, id, "Rút ngắn hạn", CONTENT, shorter).andExpect(status().isNoContent());

        assertThat(Instant.parse(workRow(room, id).get("dueAt").asText())).isEqualTo(shorter);
    }

    // T1-AC6: an edit leaves the submitted text, its submittedAt and the submission count as they were.
    @Test
    void editingWorkWithSubmissionsKeepsTheirTextTimeAndCount() throws Exception {
        Room room = room();
        String id = create(room, "Có bài nộp", Instant.now().plus(1, ChronoUnit.DAYS)).get("id").asText();
        MockHttpSession student = member(room);
        submit(student, id, "Bài đã nộp của em.").andExpect(status().isOk());
        JsonNode before = body(mvc.perform(get(url(room) + "/" + id + "/submissions").session(room.teacher()))
                .andExpect(status().isOk()).andReturn());
        String submittedAt = body(mvc.perform(get("/api/v1/classwork/" + id).session(student))
                .andExpect(status().isOk()).andReturn()).get("submittedAt").asText();

        putWork(room, id, "Đã sửa đề", "Đề bài mới về ca dao.", Instant.now().plus(2, ChronoUnit.DAYS))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/classwork/" + id).session(student))
                .andExpect(jsonPath("$.submission").value("Bài đã nộp của em."))
                .andExpect(jsonPath("$.submittedAt").value(submittedAt));
        JsonNode after = body(mvc.perform(get(url(room) + "/" + id + "/submissions").session(room.teacher()))
                .andExpect(status().isOk()).andReturn());
        assertThat(after).isEqualTo(before);
        assertThat(workRow(room, id).get("submissionCount").asLong()).isEqualTo(1);
    }

    // T1-AC7: another teacher, the owner under another of their classes, a student and an admin cannot edit; nothing changes.
    @Test
    void onlyTheOwningTeacherOfTheClassCanEditWork() throws Exception {
        Room room = room();
        String id = create(room, "Bài của lớp 7A", null).get("id").asText();
        MockHttpSession student = member(room);
        MockHttpSession otherTeacher = teacherSession();
        MockHttpSession admin = adminSession();
        JsonNode otherClass = body(mvc.perform(post("/api/v1/teacher/classes").with(csrf()).session(room.teacher())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ngữ văn 7B\",\"joinPassword\":\"ca-dao-2026\"}"))
                .andExpect(status().isCreated()).andReturn());
        String ownPath = url(room) + "/" + id;
        String otherClassPath = "/api/v1/teacher/classes/" + otherClass.get("id").asText() + "/assignments/" + id;

        editWork(otherTeacher, ownPath, "Giáo viên khác sửa", "Nội dung bị đổi.", null)
                .andExpect(status().isNotFound());
        editWork(room.teacher(), otherClassPath, "Sửa sang lớp khác", "Nội dung bị đổi.", null)
                .andExpect(status().isNotFound());
        editWork(student, ownPath, "Học sinh sửa", "Nội dung bị đổi.", null).andExpect(status().isForbidden());
        editWork(admin, ownPath, "Quản trị sửa", "Nội dung bị đổi.", null).andExpect(status().isForbidden());

        JsonNode row = workRow(room, id);
        assertThat(row.get("title").asText()).isEqualTo("Bài của lớp 7A");
        assertThat(row.get("content").asText()).isEqualTo(CONTENT);
        assertThat(row.get("dueAt").isNull()).isTrue();
    }

    // T1-AC8: blank or over-long title and text give VALIDATION_ERROR and change nothing.
    @Test
    void invalidEditsAreRefusedAndChangeNothing() throws Exception {
        Room room = room();
        String id = create(room, "Đề gốc", null).get("id").asText();
        String longTitle = "Cảm nhận ca dao ".repeat(15); // 240 characters
        String longContent = "Công cha như núi Thái Sơn. ".repeat(800); // 21,600 characters

        putWork(room, id, "   ", CONTENT, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        putWork(room, id, longTitle, CONTENT, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        putWork(room, id, "Đề mới", "   ", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        putWork(room, id, "Đề mới", longContent, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        JsonNode row = workRow(room, id);
        assertThat(row.get("title").asText()).isEqualTo("Đề gốc");
        assertThat(row.get("content").asText()).isEqualTo(CONTENT);
        assertThat(row.get("dueAt").isNull()).isTrue();
    }

    private static byte[] PdfFixtures() throws Exception {
        return com.aistudyguide.controller.attachment.PdfFixtures.textPdf(
                java.util.List.of("Than em nhu tam lua dao phat pho giua cho"));
    }

    private static byte[] png() throws Exception {
        java.awt.image.BufferedImage image =
                new java.awt.image.BufferedImage(200, 100, java.awt.image.BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private static byte[] docx(String paragraphs, String extraEntry) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write(("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>"
                    + paragraphs + "</w:body></w:document>").getBytes(StandardCharsets.UTF_8));
            if (!extraEntry.isEmpty()) {
                zip.putNextEntry(new ZipEntry(extraEntry));
                zip.write(1);
            }
        }
        return out.toByteArray();
    }

    private ResultActions extract(MockHttpSession session, String name, byte[] content) throws Exception {
        return mvc.perform(multipart("/api/v1/teacher/assignment-drafts/extract")
                .file(new MockMultipartFile("file", name, "application/octet-stream", content))
                .with(csrf()).session(session));
    }

    private static String url(Room room) {
        return "/api/v1/teacher/classes/" + room.classId() + "/assignments";
    }

    private Room room() throws Exception {
        MockHttpSession teacher = teacherSession();
        JsonNode created = body(mvc.perform(post("/api/v1/teacher/classes").with(csrf()).session(teacher)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ngữ văn 7A\",\"joinPassword\":\"ca-dao-2026\"}"))
                .andExpect(status().isCreated()).andReturn());
        return new Room(teacher, created.get("id").asText(), created.get("joinCode").asText());
    }

    private MockHttpSession member(Room room) throws Exception {
        MockHttpSession student = registerAndLogin(uniqueUsername("hs"));
        mvc.perform(post("/api/v1/classes/join").with(csrf()).session(student)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"%s\",\"password\":\"ca-dao-2026\"}".formatted(room.code())))
                .andExpect(status().isOk());
        return student;
    }

    private ResultActions postWork(Room room, String title, Instant dueAt) throws Exception {
        Map<String, Object> request = new HashMap<>(Map.of("title", title, "content", CONTENT));
        if (dueAt != null) {
            request.put("dueAt", dueAt.toString());
        }
        return mvc.perform(post(url(room)).with(csrf()).session(room.teacher())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(request)));
    }

    private JsonNode create(Room room, String title, Instant dueAt) throws Exception {
        return body(postWork(room, title, dueAt).andExpect(status().isCreated()).andReturn());
    }

    private ResultActions submit(MockHttpSession student, String id, String content) throws Exception {
        return mvc.perform(put("/api/v1/classwork/" + id + "/submission").with(csrf()).session(student)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("content", content))));
    }

    /** Full replacement with the same body as create, for a class's own assignment. */
    private ResultActions putWork(Room room, String id, String title, String content, Instant dueAt) throws Exception {
        return editWork(room.teacher(), url(room) + "/" + id, title, content, dueAt);
    }

    /** A null dueAt is left out, which removes the deadline. */
    private ResultActions editWork(MockHttpSession session, String path, String title, String content, Instant dueAt)
            throws Exception {
        Map<String, Object> request = new HashMap<>(Map.of("title", title, "content", content));
        if (dueAt != null) {
            request.put("dueAt", dueAt.toString());
        }
        return mvc.perform(put(path).with(csrf()).session(session)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(request)));
    }

    /** The teacher's current row for one assignment, read back from the class list. */
    private JsonNode workRow(Room room, String id) throws Exception {
        JsonNode list = body(mvc.perform(get(url(room)).session(room.teacher()))
                .andExpect(status().isOk()).andReturn());
        for (JsonNode row : list) {
            if (row.get("id").asText().equals(id)) {
                return row;
            }
        }
        throw new AssertionError("Assignment " + id + " is not in the class list");
    }

    /** Passes the deadline by SQL, as the existing deadline test does. */
    private void closeInThePast(String id) {
        jdbc.update("update class_assignments set due_at = ? where id = ?",
                Timestamp.from(Instant.now().minusSeconds(60)), UUID.fromString(id));
    }

    private MockHttpSession adminSession() throws Exception {
        String username = uniqueUsername("admin");
        new AdminSeeder(users, passwordEncoder, new AdminSeedProperties(username, PASSWORD)).run(null);
        return (MockHttpSession) mvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

    private MockHttpSession teacherSession() throws Exception {
        String username = uniqueUsername("gv");
        new TeacherSeeder(users, passwordEncoder, new TeacherSeedProperties(username, PASSWORD)).run(null);
        return (MockHttpSession) mvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }
}
