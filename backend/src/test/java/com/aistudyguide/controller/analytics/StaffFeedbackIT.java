package com.aistudyguide.controller.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aistudyguide.IntegrationTestBase;
import com.aistudyguide.repo.auth.UserRepository;
import com.aistudyguide.services.auth.AdminSeedProperties;
import com.aistudyguide.services.auth.AdminSeeder;
import com.aistudyguide.services.auth.TeacherSeedProperties;
import com.aistudyguide.services.auth.TeacherSeeder;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;

/** Teachers send feedback about the system; admins read it without learning who sent it. */
class StaffFeedbackIT extends IntegrationTestBase {

    private static final String PASSWORD = "mat-khau-nhan-vien-thu";

    @Autowired private UserRepository users;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void aTeacherSendsFeedbackAndAnAdminReadsItWithoutTheSender() throws Exception {
        MockHttpSession teacher = teacherSession();
        send(teacher, "BUG", "Trang bài tập tải chậm khi lớp đông.").andExpect(status().isCreated())
                .andExpect(jsonPath("$.category").value("BUG"));

        JsonNode list = body(mvc.perform(get("/api/v1/admin/feedback").session(adminSession()))
                .andExpect(status().isOk()).andReturn());
        JsonNode mine = null;
        for (JsonNode item : list) {
            if (item.get("comment").asText().equals("Trang bài tập tải chậm khi lớp đông.")) {
                mine = item;
            }
        }
        assertThat(mine).isNotNull();
        assertThat(mine.size()).isEqualTo(4);
        assertThat(mine.get("senderRole").asText()).isEqualTo("TEACHER");
        assertThat(mine.get("category").asText()).isEqualTo("BUG");
    }

    @Test
    void feedbackIsValidatedAndOnlyForTheRightRoles() throws Exception {
        MockHttpSession teacher = teacherSession();
        send(teacher, "BUG", "   ").andExpect(status().isBadRequest());
        send(teacher, "BUG", "x".repeat(1001)).andExpect(status().isBadRequest());
        // The student-only categories do not apply here.
        send(teacher, "ANSWER_LEAK", "Không đúng loại.").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        MockHttpSession student = registerAndLogin(uniqueUsername("hs"));
        send(student, "BUG", "Em là học sinh.").andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/feedback").session(teacher)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/feedback").session(student)).andExpect(status().isForbidden());
    }

    private ResultActions send(MockHttpSession session, String category, String comment) throws Exception {
        return mvc.perform(post("/api/v1/teacher/feedback").with(csrf()).session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("category", category, "comment", comment))));
    }

    private MockHttpSession teacherSession() throws Exception {
        String username = uniqueUsername("gv");
        new TeacherSeeder(users, passwordEncoder, new TeacherSeedProperties(username, PASSWORD)).run(null);
        return login(username);
    }

    private MockHttpSession adminSession() throws Exception {
        String username = uniqueUsername("admin");
        new AdminSeeder(users, passwordEncoder, new AdminSeedProperties(username, PASSWORD)).run(null);
        return login(username);
    }

    private MockHttpSession login(String username) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }
}
