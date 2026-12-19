package com.aistudyguide.controller.classroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aistudyguide.IntegrationTestBase;
import com.aistudyguide.entity.auth.User;
import com.aistudyguide.repo.auth.UserRepository;
import com.aistudyguide.services.auth.AdminSeedProperties;
import com.aistudyguide.services.auth.AdminSeeder;
import com.aistudyguide.services.auth.TeacherSeedProperties;
import com.aistudyguide.services.auth.TeacherSeeder;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;

class ClassroomIT extends IntegrationTestBase {

    private static final String PASSWORD = "mat-khau-giang-vien-thu";
    private static final String CLASS_PASSWORD = "ca-dao-2026";

    @Autowired private UserRepository users;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void studentJoinsWithCodeAndPasswordAndTeacherSeesOnlyNameAndDate() throws Exception {
        MockHttpSession teacher = teacherSession();
        JsonNode created = createClass(teacher, "Ngữ văn 7A");
        assertThat(created.get("joinCode").asText()).matches("[A-HJ-NP-Z2-9]{8}");
        assertThat(fieldNames(created)).containsExactlyInAnyOrder("id", "name", "joinCode", "memberCount", "createdAt");

        MockHttpSession student = registerAndLogin(uniqueUsername("hs"));
        String code = created.get("joinCode").asText();
        // Typed with spaces, a hyphen and lower case, as a student might copy it.
        String typed = " " + code.substring(0, 4).toLowerCase() + "-" + code.substring(4) + " ";
        join(student, typed, CLASS_PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ngữ văn 7A"))
                .andExpect(jsonPath("$.teacherName").value("Giảng viên"))
                .andExpect(jsonPath("$.joinCode").doesNotExist());
        join(student, code, CLASS_PASSWORD).andExpect(status().isOk());
        mvc.perform(get("/api/v1/classes").session(student))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));

        JsonNode members = body(mvc.perform(get("/api/v1/teacher/classes/" + created.get("id").asText() + "/members")
                .session(teacher)).andExpect(status().isOk()).andReturn());
        assertThat(members).hasSize(1);
        assertThat(fieldNames(members.get(0))).containsExactlyInAnyOrder("id", "displayName", "joinedAt");
        assertThat(members.get(0).get("displayName").asText()).isEqualTo("Mèo Con");
        mvc.perform(get("/api/v1/teacher/classes").session(teacher))
                .andExpect(jsonPath("$[0].memberCount").value(1));
    }

    @Test
    void wrongCodeAndWrongPasswordLookTheSameAndRepeatedGuessesAreBlocked() throws Exception {
        String code = createClass(teacherSession(), "Ngữ văn 8B").get("joinCode").asText();
        MockHttpSession student = registerAndLogin(uniqueUsername("hs"));

        JsonNode wrongPassword = body(join(student, code, "sai-mat-khau")
                .andExpect(status().isBadRequest()).andReturn());
        JsonNode wrongCode = body(join(student, "ZZZZZZZZ", CLASS_PASSWORD)
                .andExpect(status().isBadRequest()).andReturn());
        assertThat(wrongCode.get("code")).isEqualTo(wrongPassword.get("code"));
        assertThat(wrongCode.get("message")).isEqualTo(wrongPassword.get("message"));

        for (int i = 0; i < 3; i++) {
            join(student, code, "sai-mat-khau").andExpect(status().isBadRequest());
        }
        join(student, code, CLASS_PASSWORD).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_JOIN_ATTEMPTS"));
        // Another student is not affected.
        join(registerAndLogin(uniqueUsername("hs")), code, CLASS_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void classesAreScopedToTheirTeacherAndRoles() throws Exception {
        MockHttpSession teacher = teacherSession();
        String id = createClass(teacher, "Ngữ văn 6C").get("id").asText();
        MockHttpSession other = teacherSession();
        mvc.perform(get("/api/v1/teacher/classes").session(other)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/teacher/classes/" + id + "/members").session(other))
                .andExpect(status().isNotFound());

        MockHttpSession student = registerAndLogin(uniqueUsername("hs"));
        mvc.perform(get("/api/v1/teacher/classes")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/teacher/classes").session(student)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/me").session(teacher)).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("TEACHER"))
                .andExpect(jsonPath("$.profileComplete").value(true));
        mvc.perform(get("/api/v1/assignments").session(teacher)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/documents").session(teacher)).andExpect(status().isForbidden());
        join(teacher, "ZZZZZZZZ", CLASS_PASSWORD).andExpect(status().isForbidden());

        String admin = uniqueUsername("admin");
        new AdminSeeder(users, passwordEncoder, new AdminSeedProperties(admin, PASSWORD)).run(null);
        seed(admin);
        assertThat(users.findByUsernameIgnoreCase(admin).orElseThrow().getRole()).isEqualTo(User.Role.ADMIN);
        mvc.perform(get("/api/v1/teacher/classes").session(login(admin))).andExpect(status().isForbidden());
    }

    @Test
    void studentLeavesAndTeacherRemovesAMember() throws Exception {
        MockHttpSession teacher = teacherSession();
        JsonNode created = createClass(teacher, "Ngữ văn 7D");
        String id = created.get("id").asText();
        String code = created.get("joinCode").asText();
        MockHttpSession leaving = registerAndLogin(uniqueUsername("hs"));
        MockHttpSession removed = registerAndLogin(uniqueUsername("hs"));
        join(leaving, code, CLASS_PASSWORD).andExpect(status().isOk());

        mvc.perform(delete("/api/v1/classes/" + id + "/membership").with(csrf()).session(leaving))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/classes/" + id + "/membership").with(csrf()).session(leaving))
                .andExpect(status().isNotFound());

        join(removed, code, CLASS_PASSWORD).andExpect(status().isOk());
        String memberUrl = "/api/v1/teacher/classes/" + id + "/members/" + memberId(teacher, id);
        mvc.perform(delete(memberUrl).with(csrf()).session(teacherSession())).andExpect(status().isNotFound());
        mvc.perform(delete(memberUrl).with(csrf()).session(removed)).andExpect(status().isForbidden());
        mvc.perform(delete(memberUrl).with(csrf()).session(teacher)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/classes").session(removed)).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void aMemberIdOnlyWorksInItsOwnClass() throws Exception {
        MockHttpSession teacher = teacherSession();
        JsonNode first = createClass(teacher, "Ngữ văn 8C");
        String second = createClass(teacher, "Ngữ văn 8D").get("id").asText();
        join(registerAndLogin(uniqueUsername("hs")), first.get("joinCode").asText(), CLASS_PASSWORD)
                .andExpect(status().isOk());
        String member = memberId(teacher, first.get("id").asText());
        mvc.perform(delete("/api/v1/teacher/classes/" + second + "/members/" + member).with(csrf()).session(teacher))
                .andExpect(status().isNotFound());
    }

    @Test
    void teacherChangesThePasswordAndDeletesTheClass() throws Exception {
        MockHttpSession teacher = teacherSession();
        JsonNode created = createClass(teacher, "Ngữ văn 9B");
        String url = "/api/v1/teacher/classes/" + created.get("id").asText();
        String code = created.get("joinCode").asText();
        MockHttpSession member = registerAndLogin(uniqueUsername("hs"));
        join(member, code, CLASS_PASSWORD).andExpect(status().isOk());

        MockHttpSession other = teacherSession();
        changePassword(other, url, "tuc-ngu-2026").andExpect(status().isNotFound());
        mvc.perform(delete(url).with(csrf()).session(other)).andExpect(status().isNotFound());
        changePassword(teacher, url, "12345").andExpect(status().isBadRequest());
        changePassword(teacher, url, "tuc-ngu-2026").andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/classes").session(member)).andExpect(jsonPath("$.length()").value(1));
        MockHttpSession newcomer = registerAndLogin(uniqueUsername("hs"));
        join(newcomer, code, CLASS_PASSWORD).andExpect(status().isBadRequest());
        join(newcomer, code, "tuc-ngu-2026").andExpect(status().isOk());

        mvc.perform(delete(url).with(csrf()).session(teacher)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/classes").session(member)).andExpect(jsonPath("$.length()").value(0));
        join(newcomer, code, "tuc-ngu-2026").andExpect(status().isBadRequest());
    }

    // T2-AC1: the trimmed name is saved and seen by the teacher and by a member; join code and member count are unchanged.
    @Test
    void renamingTrimsTheNameAndKeepsTheJoinCodeAndMembers() throws Exception {
        MockHttpSession teacher = teacherSession();
        JsonNode created = createClass(teacher, "Ngữ văn 7A");
        String id = created.get("id").asText();
        String code = created.get("joinCode").asText();
        MockHttpSession member = registerAndLogin(uniqueUsername("hs"));
        join(member, code, CLASS_PASSWORD).andExpect(status().isOk());

        rename(teacher, id, "  Ngữ văn 7B  ").andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/teacher/classes").session(teacher))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Ngữ văn 7B"))
                .andExpect(jsonPath("$[0].joinCode").value(code))
                .andExpect(jsonPath("$[0].memberCount").value(1));
        mvc.perform(get("/api/v1/classes").session(member))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Ngữ văn 7B"));
    }

    // T2-AC2: a blank name or one of 101 characters gives VALIDATION_ERROR; 100 characters is accepted. A refused name
    // changes nothing.
    @Test
    void renamingNeedsANameOfAtMost100Characters() throws Exception {
        MockHttpSession teacher = teacherSession();
        String id = createClass(teacher, "Ngữ văn 7A").get("id").asText();

        rename(teacher, id, "").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        rename(teacher, id, "   ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        String tooLong = "Lớp " + "9".repeat(97);
        assertThat(tooLong).hasSize(101);
        rename(teacher, id, tooLong).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(get("/api/v1/teacher/classes").session(teacher)).andExpect(jsonPath("$[0].name").value("Ngữ văn 7A"));

        String longest = "Lớp " + "9".repeat(96);
        assertThat(longest).hasSize(100);
        rename(teacher, id, longest).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/teacher/classes").session(teacher)).andExpect(jsonPath("$[0].name").value(longest));
    }

    // T2-AC3: another teacher gets 404; a student and an admin get 403; the name is unchanged.
    @Test
    void onlyTheOwningTeacherCanRename() throws Exception {
        MockHttpSession teacher = teacherSession();
        String id = createClass(teacher, "Ngữ văn 7A").get("id").asText();

        rename(teacherSession(), id, "Lớp của người khác").andExpect(status().isNotFound());
        rename(registerAndLogin(uniqueUsername("hs")), id, "Học sinh đổi tên").andExpect(status().isForbidden());
        rename(adminSession(), id, "Quản trị đổi tên").andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/teacher/classes").session(teacher)).andExpect(jsonPath("$[0].name").value("Ngữ văn 7A"));
    }

    private ResultActions rename(MockHttpSession session, String classId, String name) throws Exception {
        return mvc.perform(put("/api/v1/teacher/classes/" + classId + "/name").with(csrf()).session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("name", name))));
    }

    private MockHttpSession adminSession() throws Exception {
        String username = uniqueUsername("admin");
        new AdminSeeder(users, passwordEncoder, new AdminSeedProperties(username, PASSWORD)).run(null);
        return login(username);
    }

    private String memberId(MockHttpSession teacher, String classId) throws Exception {
        return body(mvc.perform(get("/api/v1/teacher/classes/" + classId + "/members").session(teacher))
                .andExpect(status().isOk()).andReturn()).get(0).get("id").asText();
    }

    private ResultActions changePassword(MockHttpSession teacher, String classUrl, String password) throws Exception {
        return mvc.perform(put(classUrl + "/password").with(csrf()).session(teacher)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("joinPassword", password))));
    }

    @Test
    void classNeedsANameAndALongEnoughPassword() throws Exception {
        MockHttpSession teacher = teacherSession();
        postClass(teacher, " ", CLASS_PASSWORD).andExpect(status().isBadRequest());
        postClass(teacher, "Ngữ văn 9A", "12345").andExpect(status().isBadRequest());
    }

    @Test
    void seedingNeverPromotesAStudent() throws Exception {
        String student = uniqueUsername("hs");
        registerAndLogin(student);
        seed(student);
        assertThat(users.findByUsernameIgnoreCase(student).orElseThrow().getRole()).isEqualTo(User.Role.STUDENT);
    }

    private void seed(String username) {
        new TeacherSeeder(users, passwordEncoder, new TeacherSeedProperties(username, PASSWORD)).run(null);
    }

    private MockHttpSession teacherSession() throws Exception {
        String username = uniqueUsername("gv");
        seed(username);
        return login(username);
    }

    private MockHttpSession login(String username) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("username", username, "password", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

    private JsonNode createClass(MockHttpSession teacher, String name) throws Exception {
        return body(postClass(teacher, name, CLASS_PASSWORD).andExpect(status().isCreated()).andReturn());
    }

    private ResultActions postClass(MockHttpSession teacher, String name, String password) throws Exception {
        return mvc.perform(post("/api/v1/teacher/classes").with(csrf()).session(teacher)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("name", name, "joinPassword", password))));
    }

    private ResultActions join(MockHttpSession student, String code, String password) throws Exception {
        return mvc.perform(post("/api/v1/classes/join").with(csrf()).session(student)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("code", code, "password", password))));
    }

    private static List<String> fieldNames(JsonNode node) {
        List<String> names = new ArrayList<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }
}
