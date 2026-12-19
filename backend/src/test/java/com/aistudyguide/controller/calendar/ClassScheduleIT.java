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
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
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
    private static final String CLASS_PASSWORD = "ca-dao-2026";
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

    // T6-AC1: the stored times are the wall-clock times sent, whatever the JVM's timezone.
    @Test
    void sessionTimesAreStoredAsSentInAnyServerTimezone() throws Exception {
        MockHttpSession teacher = teacherSession();
        String classId = createClass(teacher);
        TimeZone original = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        try {
            save(teacher, scheduleUrl(classId), "5", "07:00", "08:30", "2026-01-05", "2026-05-31", "Phòng 201")
                    .andExpect(status().isCreated());
            mvc.perform(get(scheduleUrl(classId)).session(teacher))
                    .andExpect(jsonPath("$[0].startTime").value("07:00:00"))
                    .andExpect(jsonPath("$[0].endTime").value("08:30:00"));
        } finally {
            TimeZone.setDefault(original);
        }
        assertThat(jdbc.queryForObject("select start_time || '-' || end_time from class_schedules where class_id = ?",
                String.class, UUID.fromString(classId))).isEqualTo("07:00:00-08:30:00");
    }

    // T2-AC4: linked with two synced sessions: one token request, the two old events deleted, two new events with the new
    // name and no join code or password, and both sessions synced with new ids.
    @Test
    void renamingRecreatesSyncedEventsWithTheNewName() throws Exception {
        MockHttpSession teacher = teacherSession();
        String classId = createClass(teacher, "Ngữ văn 7A");
        linkGoogle(teacher);
        saveWeekly(teacher, classId, "2");
        saveWeekly(teacher, classId, "4");
        List<String> oldIds = eventIds(classId);
        assertThat(oldIds).hasSize(2).doesNotContainNull();

        clearGoogleLog();
        rename(teacher, classId, "Ngữ văn 7B").andExpect(status().isNoContent());

        assertThat(GOOGLE.requests).containsExactly("token", "DELETE events", "POST events", "DELETE events", "POST events");
        assertThat(GOOGLE.deletedEvents).containsExactlyInAnyOrderElementsOf(oldIds);
        String joinCode = jdbc.queryForObject("select join_code from classes where id = ?", String.class, UUID.fromString(classId));
        assertThat(GOOGLE.eventBodies).hasSize(2);
        for (String event : GOOGLE.eventBodies) {
            assertThat(json.readTree(event).get("summary").asText()).isEqualTo("Ngữ văn 7B");
            assertThat(event).doesNotContain(joinCode).doesNotContain(CLASS_PASSWORD);
        }
        List<String> newIds = eventIds(classId);
        assertThat(newIds).hasSize(2).doesNotContainNull().doesNotContainAnyElementsOf(oldIds);
        mvc.perform(get(scheduleUrl(classId)).session(teacher))
                .andExpect(jsonPath("$[0].synced").value(true)).andExpect(jsonPath("$[1].synced").value(true));
    }

    // T2-AC5: linked and synced, the same name with spaces around it: 204, no request to Google, the event ids stay.
    @Test
    void sameNameWithSpacesSendsNothingToGoogle() throws Exception {
        MockHttpSession teacher = teacherSession();
        String classId = createClass(teacher, "Ngữ văn 7A");
        linkGoogle(teacher);
        saveWeekly(teacher, classId, "2");
        List<String> before = eventIds(classId);

        clearGoogleLog();
        rename(teacher, classId, "  Ngữ văn 7A  ").andExpect(status().isNoContent());

        assertThat(GOOGLE.requests).isEmpty();
        assertThat(eventIds(classId)).isEqualTo(before).doesNotContainNull();
        assertThat(className(classId)).isEqualTo("Ngữ văn 7A");
    }

    // T2-AC6: linked, the class has only an unsynced session while another class has a synced one: 204, no request to
    // Google, and both sessions are unchanged.
    @Test
    void classWithOnlyUnsyncedSessionsSendsNothingToGoogle() throws Exception {
        MockHttpSession teacher = teacherSession();
        String early = createClass(teacher, "Ngữ văn 6A");
        saveWeekly(teacher, early, "3");
        assertThat(eventIds(early)).containsExactly((String) null);
        linkGoogle(teacher);
        String other = createClass(teacher, "Ngữ văn 6B");
        saveWeekly(teacher, other, "5");
        List<String> otherBefore = eventIds(other);
        assertThat(otherBefore).hasSize(1).doesNotContainNull();

        clearGoogleLog();
        rename(teacher, early, "Ngữ văn 6A mới").andExpect(status().isNoContent());

        assertThat(GOOGLE.requests).isEmpty();
        assertThat(eventIds(early)).containsExactly((String) null);
        mvc.perform(get(scheduleUrl(early)).session(teacher)).andExpect(jsonPath("$[0].synced").value(false));
        assertThat(eventIds(other)).isEqualTo(otherBefore);
        assertThat(className(early)).isEqualTo("Ngữ văn 6A mới");
    }

    // T2-AC7: synced, then unlinked: 204, the name changes, no request to Google after the unlink, the event id stays.
    @Test
    void unlinkedTeacherKeepsTheEventIdsAndSendsNothingToGoogle() throws Exception {
        MockHttpSession teacher = teacherSession();
        String classId = createClass(teacher, "Ngữ văn 7C");
        linkGoogle(teacher);
        saveWeekly(teacher, classId, "2");
        List<String> before = eventIds(classId);
        assertThat(before).hasSize(1).doesNotContainNull();

        mvc.perform(delete("/api/v1/teacher/google").with(csrf()).session(teacher)).andExpect(status().isNoContent());
        clearGoogleLog();
        rename(teacher, classId, "Ngữ văn 7D").andExpect(status().isNoContent());

        assertThat(GOOGLE.requests).isEmpty();
        assertThat(eventIds(classId)).isEqualTo(before);
        assertThat(className(classId)).isEqualTo("Ngữ văn 7D");
    }

    // T2-AC8: the Google event calls fail: 204, the name changes and the session stays unsynced; after Google recovers,
    // the sync creates the event with the new name.
    @Test
    void failedEventCallsKeepTheRenameAndTheSyncCreatesTheEventLater() throws Exception {
        MockHttpSession teacher = teacherSession();
        String classId = createClass(teacher, "Ngữ văn 8A");
        linkGoogle(teacher);
        saveWeekly(teacher, classId, "6");

        clearGoogleLog();
        GOOGLE.failEvents = true;
        try {
            rename(teacher, classId, "Ngữ văn 8B").andExpect(status().isNoContent());
            assertThat(className(classId)).isEqualTo("Ngữ văn 8B");
            assertThat(eventIds(classId)).containsExactly((String) null);
            mvc.perform(get(scheduleUrl(classId)).session(teacher)).andExpect(jsonPath("$[0].synced").value(false));
        } finally {
            GOOGLE.failEvents = false;
        }

        clearGoogleLog();
        mvc.perform(post("/api/v1/teacher/schedule/sync").with(csrf()).session(teacher))
                .andExpect(status().isOk()).andExpect(jsonPath("$.failed").value(0));
        assertThat(GOOGLE.eventBodies).hasSize(1);
        assertThat(json.readTree(GOOGLE.eventBodies.get(0)).get("summary").asText()).isEqualTo("Ngữ văn 8B");
        assertThat(eventIds(classId)).doesNotContainNull();
        mvc.perform(get(scheduleUrl(classId)).session(teacher)).andExpect(jsonPath("$[0].synced").value(true));
    }

    // T2-AC9: the token call fails with 500 (still linked): same result as T2-AC8, and no event request is made.
    @Test
    void aFailingTokenCallKeepsTheRenameAndMakesNoEventRequest() throws Exception {
        MockHttpSession teacher = teacherSession();
        String classId = createClass(teacher, "Ngữ văn 9C");
        linkGoogle(teacher);
        saveWeekly(teacher, classId, "6");

        clearGoogleLog();
        GOOGLE.failTokens = true;
        try {
            rename(teacher, classId, "Ngữ văn 9D").andExpect(status().isNoContent());
            assertThat(GOOGLE.requests).containsExactly("token");
            assertThat(className(classId)).isEqualTo("Ngữ văn 9D");
            assertThat(eventIds(classId)).containsExactly((String) null);
            mvc.perform(get(scheduleUrl(classId)).session(teacher)).andExpect(jsonPath("$[0].synced").value(false));
            mvc.perform(get("/api/v1/teacher/google/status").session(teacher)).andExpect(jsonPath("$.linked").value(true));
        } finally {
            GOOGLE.failTokens = false;
        }

        clearGoogleLog();
        mvc.perform(post("/api/v1/teacher/schedule/sync").with(csrf()).session(teacher))
                .andExpect(status().isOk()).andExpect(jsonPath("$.failed").value(0));
        assertThat(GOOGLE.eventBodies).hasSize(1);
        assertThat(json.readTree(GOOGLE.eventBodies.get(0)).get("summary").asText()).isEqualTo("Ngữ văn 9D");
        mvc.perform(get(scheduleUrl(classId)).session(teacher)).andExpect(jsonPath("$[0].synced").value(true));
    }

    private static void clearGoogleLog() {
        GOOGLE.requests.clear();
        GOOGLE.eventBodies.clear();
        GOOGLE.deletedEvents.clear();
    }

    private void linkGoogle(MockHttpSession teacher) throws Exception {
        String state = state(body(mvc.perform(get("/api/v1/teacher/google/connect").session(teacher)).andReturn()).get("url").asText());
        mvc.perform(get("/api/v1/teacher/google/callback").param("code", "abc").param("state", state).session(teacher))
                .andExpect(status().isFound()).andExpect(header().string("Location", "/teacher/schedule?google=connected"));
    }

    /** A weekly session from 08:00 to 09:30 on the given weekday, in the teacher's class. */
    private void saveWeekly(MockHttpSession teacher, String classId, String weekday) throws Exception {
        save(teacher, scheduleUrl(classId), weekday, "08:00", "09:30", "2026-01-05", "2026-05-31", "Phòng 201")
                .andExpect(status().isCreated());
    }

    private ResultActions rename(MockHttpSession teacher, String classId, String name) throws Exception {
        return mvc.perform(put("/api/v1/teacher/classes/" + classId + "/name").with(csrf()).session(teacher)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("name", name))));
    }

    private List<String> eventIds(String classId) {
        return jdbc.queryForList("select google_event_id from class_schedules where class_id = ? order by weekday, start_time",
                String.class, UUID.fromString(classId));
    }

    private String className(String classId) {
        return jdbc.queryForObject("select name from classes where id = ?", String.class, UUID.fromString(classId));
    }

    private static String scheduleUrl(String classId) {
        return "/api/v1/teacher/classes/" + classId + "/schedule";
    }

    private String createClass(MockHttpSession teacher, String name) throws Exception {
        return body(mvc.perform(post("/api/v1/teacher/classes").with(csrf()).session(teacher)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", name, "joinPassword", CLASS_PASSWORD))))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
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
