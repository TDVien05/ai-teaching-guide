package com.aistudyguide.controller.calendar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aistudyguide.IntegrationTestBase;
import com.aistudyguide.repo.auth.UserRepository;
import com.aistudyguide.services.auth.TeacherSeedProperties;
import com.aistudyguide.services.auth.TeacherSeeder;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.ResultActions;

/** The weekly schedule, and linking Google (a fake Google over real HTTP). */
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ClassScheduleIT extends IntegrationTestBase {

    private static final String PASSWORD = "mat-khau-giang-vien-thu";
    static final FakeGoogle GOOGLE;

    static {
        try {
            GOOGLE = new FakeGoogle();
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void google(DynamicPropertyRegistry registry) {
        registry.add("app.google.client-id", () -> "client-id");
        registry.add("app.google.client-secret", () -> "client-secret");
        registry.add("app.google.redirect-uri", () -> "http://localhost/api/v1/teacher/google/callback");
        registry.add("app.google.token-key", () -> "a-long-random-key-for-tests-only");
        registry.add("app.google.token-url", () -> GOOGLE.base() + "/token");
        registry.add("app.google.revoke-url", () -> GOOGLE.base() + "/revoke");
        registry.add("app.google.api-base-url", () -> GOOGLE.base() + "/calendar/v3");
    }

    @AfterAll
    static void stop() {
        GOOGLE.stop();
    }

    @Autowired private UserRepository users;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void validatesOwnsAndDeletesSessions() throws Exception {
        MockHttpSession teacher = teacherSession();
        String classId = createClass(teacher);
        String url = "/api/v1/teacher/classes/" + classId + "/schedule";

        JsonNode created = body(save(teacher, url, "2", "08:00", "09:30", "2026-01-05", "2026-05-31", "Phòng 201")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.synced").value(false)).andReturn());
        String id = created.get("id").asText();
        mvc.perform(get(url).session(teacher)).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].weekday").value(2));

        save(teacher, url, "2", "09:00", "08:00", "2026-01-05", "2026-05-31", "").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TIME_RANGE"));
        save(teacher, url, "2", "08:00", "09:00", "2026-06-01", "2026-05-01", "").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_DATE_RANGE"));
        // 5–6 January 2026 are a Monday and a Tuesday: no Sunday in between.
        save(teacher, url, "7", "08:00", "09:00", "2026-01-05", "2026-01-06", "").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NO_SESSION_IN_RANGE"));
        save(teacher, url, "9", "08:00", "09:00", "2026-01-05", "2026-05-31", "").andExpect(status().isBadRequest());

        MockHttpSession other = teacherSession();
        mvc.perform(get(url).session(other)).andExpect(status().isNotFound());
        mvc.perform(delete(url + "/" + id).with(csrf()).session(other)).andExpect(status().isNotFound());
        mvc.perform(get(url).session(registerAndLogin(uniqueUsername("hs")))).andExpect(status().isForbidden());

        mvc.perform(delete(url + "/" + id).with(csrf()).session(teacher)).andExpect(status().isNoContent());
        mvc.perform(get(url).session(teacher)).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void linkingChecksTheStateStoresTheTokenEncryptedAndSyncsEvents() throws Exception {
        MockHttpSession teacher = teacherSession();
        String classId = createClass(teacher);
        String url = "/api/v1/teacher/classes/" + classId + "/schedule";

        mvc.perform(get("/api/v1/teacher/google/status").session(teacher))
                .andExpect(jsonPath("$.configured").value(true)).andExpect(jsonPath("$.linked").value(false));

        // A schedule made before linking stays unsynced until the teacher syncs.
        String early = body(save(teacher, url, "3", "13:00", "14:30", "2026-01-05", "2026-05-31", "Phòng 105")
                .andExpect(status().isCreated()).andReturn()).get("id").asText();

        // A callback with the wrong state is refused and links nothing.
        mvc.perform(get("/api/v1/teacher/google/connect").session(teacher)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/teacher/google/callback").param("code", "abc").param("state", "wrong").session(teacher))
                .andExpect(status().isFound()).andExpect(header().string("Location", "/teacher/schedule?google=error"));
        mvc.perform(get("/api/v1/teacher/google/status").session(teacher)).andExpect(jsonPath("$.linked").value(false));

        String state = state(body(mvc.perform(get("/api/v1/teacher/google/connect").session(teacher)).andReturn()).get("url").asText());
        mvc.perform(get("/api/v1/teacher/google/callback").param("code", "abc").param("state", state).session(teacher))
                .andExpect(status().isFound()).andExpect(header().string("Location", "/teacher/schedule?google=connected"));
        mvc.perform(get("/api/v1/teacher/google/status").session(teacher)).andExpect(jsonPath("$.linked").value(true));

        var stored = jdbc.queryForList("select refresh_token_enc from teacher_google_links", String.class);
        assertThat(stored).isNotEmpty().allSatisfy(token -> assertThat(token).isNotBlank().doesNotContain(FakeGoogle.REFRESH_TOKEN));

        // New sessions are created in Google right away; the early one needs a sync.
        GOOGLE.eventBodies.clear();
        save(teacher, url, "5", "07:00", "08:30", "2026-01-05", "2026-05-31", "Phòng 201")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.synced").value(true));
        assertThat(GOOGLE.eventBodies).hasSize(1);
        assertThat(GOOGLE.eventBodies.get(0)).contains("RRULE:FREQ=WEEKLY;BYDAY=FR").contains("Ngữ văn 7A").contains("Phòng 201");
        // Nothing that identifies the class's students or its join details is sent.
        String joinCode = jdbc.queryForObject("select join_code from classes where id = ?", String.class, UUID.fromString(classId));
        assertThat(GOOGLE.eventBodies.get(0)).doesNotContain(joinCode).doesNotContain("ca-dao-2026");

        mvc.perform(post("/api/v1/teacher/schedule/sync").with(csrf()).session(teacher))
                .andExpect(status().isOk()).andExpect(jsonPath("$.failed").value(0));
        assertThat(jdbc.queryForObject("select google_event_id from class_schedules where id = ?", String.class,
                UUID.fromString(early))).isNotNull();

        // Unlinking revokes the grant and forgets the token.
        mvc.perform(delete("/api/v1/teacher/google").with(csrf()).session(teacher)).andExpect(status().isNoContent());
        assertThat(GOOGLE.requests).contains("revoke");
        mvc.perform(get("/api/v1/teacher/google/status").session(teacher)).andExpect(jsonPath("$.linked").value(false));
    }

    @Test
    void aFailingGoogleStillSavesTheSchedule() throws Exception {
        MockHttpSession teacher = teacherSession();
        String classId = createClass(teacher);
        String state = state(body(mvc.perform(get("/api/v1/teacher/google/connect").session(teacher)).andReturn()).get("url").asText());
        mvc.perform(get("/api/v1/teacher/google/callback").param("code", "abc").param("state", state).session(teacher))
                .andExpect(status().isFound());

        GOOGLE.failEvents = true;
        try {
            save(teacher, "/api/v1/teacher/classes/" + classId + "/schedule", "1", "08:00", "09:00", "2026-01-05", "2026-05-31", "")
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.synced").value(false));
            mvc.perform(post("/api/v1/teacher/schedule/sync").with(csrf()).session(teacher))
                    .andExpect(jsonPath("$.failed").value(1));
        } finally {
            GOOGLE.failEvents = false;
        }
    }

    private static String state(String url) {
        return java.net.URLDecoder.decode(url.replaceAll(".*[?&]state=([^&]+).*", "$1"), java.nio.charset.StandardCharsets.UTF_8);
    }

    private ResultActions save(MockHttpSession session, String url, String weekday, String start, String end, String from,
                               String to, String room) throws Exception {
        return mvc.perform(post(url).with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("weekday", Integer.parseInt(weekday), "startTime", start, "endTime", end,
                        "startsOn", from, "endsOn", to, "room", room))));
    }

    private String createClass(MockHttpSession teacher) throws Exception {
        return body(mvc.perform(post("/api/v1/teacher/classes").with(csrf()).session(teacher)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ngữ văn 7A\",\"joinPassword\":\"ca-dao-2026\"}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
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
