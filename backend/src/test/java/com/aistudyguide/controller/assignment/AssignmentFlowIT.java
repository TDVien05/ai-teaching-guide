package com.aistudyguide.controller.assignment;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aistudyguide.IntegrationTestBase;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;

class AssignmentFlowIT extends IntegrationTestBase {

    private static final String PROMPT = "Nêu cảm nghĩ của em về tình cảm gia đình trong bài ca dao đã học.";

    @Test
    void createListGetConfirmAndRequestRoadmapWithoutLlm() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("asg"));
        UUID id = createTextAssignment(session, PROMPT);

        mvc.perform(get("/api/v1/assignments").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].status").value("DRAFT"))
                .andExpect(jsonPath("$.items[0].progress.totalSteps").value(0));

        mvc.perform(get("/api/v1/assignments/{id}/extraction", id).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value(PROMPT))
                .andExpect(jsonPath("$.requiresConfirmation").value(true));

        // Prompt not confirmed yet -> 422
        mvc.perform(post("/api/v1/assignments/{id}/roadmap", id).with(csrf()).session(session))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INPUT_NEEDS_CONFIRMATION"));

        mvc.perform(patch("/api/v1/assignments/{id}/prompt", id).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("promptText", PROMPT + "\r\n"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.confirmedPromptText").value(PROMPT))
                .andExpect(jsonPath("$.confirmedAt").isNotEmpty());

        // No OpenRouter key -> 503 LLM_NOT_CONFIGURED, no fake roadmap is created
        mvc.perform(post("/api/v1/assignments/{id}/roadmap", id).with(csrf()).session(session))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("LLM_NOT_CONFIGURED"));

        mvc.perform(get("/api/v1/assignments/{id}", id).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roadmap").isEmpty())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void otherUsersCannotSeeOrModifyAssignment() throws Exception {
        MockHttpSession owner = registerAndLogin(uniqueUsername("owner"));
        MockHttpSession intruder = registerAndLogin(uniqueUsername("intruder"));
        UUID id = createTextAssignment(owner, PROMPT);

        mvc.perform(get("/api/v1/assignments/{id}", id).session(intruder))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(patch("/api/v1/assignments/{id}/prompt", id).with(csrf()).session(intruder)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"promptText\":\"bị sửa\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/assignments/{id}", id).with(csrf()).session(intruder))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/assignments").session(intruder))
                .andExpect(jsonPath("$.totalItems").value(0));

        mvc.perform(get("/api/v1/assignments/{id}", id).session(owner)).andExpect(status().isOk());
    }

    @Test
    void idempotencyKeyPreventsDuplicates() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("idem"));
        String body = json.writeValueAsString(java.util.Map.of("grade", 8, "inputType", "TEXT", "promptText", PROMPT));
        String key = UUID.randomUUID().toString();

        String first = mvc.perform(post("/api/v1/assignments").with(csrf()).session(session)
                        .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Bài tập mới"))
                .andReturn().getResponse().getContentAsString();
        String firstId = json.readTree(first).get("id").asText();

        mvc.perform(post("/api/v1/assignments").with(csrf()).session(session)
                        .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstId));

        mvc.perform(get("/api/v1/assignments").session(session))
                .andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    void fileAssignmentsStartEmptyAndOnlyLiteratureIsAccepted() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("inp"));
        mvc.perform(post("/api/v1/assignments").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"grade\":7,\"inputType\":\"IMAGE\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.subject").value("Ngữ văn"))
                .andExpect(jsonPath("$.draftPromptText").isEmpty());
        mvc.perform(post("/api/v1/assignments").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"grade\":7,\"inputType\":\"TEXT\",\"subject\":\"Toán\",\"promptText\":\"abc\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNKNOWN_SUBJECT"));
        mvc.perform(post("/api/v1/assignments").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"grade\":7,\"inputType\":\"TEXT\",\"promptText\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PROMPT_REQUIRED"));
    }

    @Test
    void deleteRemovesAssignment() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("rm"));
        UUID id = createTextAssignment(session, PROMPT);
        mvc.perform(delete("/api/v1/assignments/{id}", id).with(csrf()).session(session))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/assignments/{id}", id).session(session))
                .andExpect(status().isNotFound());
    }
}
