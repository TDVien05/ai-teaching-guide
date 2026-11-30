package com.aistudyguide;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Base class for integration tests: a real Spring context + PostgreSQL 17 (Testcontainers) + Flyway V1.
 * OpenRouter is left empty, just like running Compose without a key.
 */
@SpringBootTest(properties = {"app.llm.api-key=", "app.llm.model=", "app.embedding.model=",
        "app.knowledge.neo4j-uri=",
        "app.upload.dir=${java.io.tmpdir}/aisg-test-uploads"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTestBase {

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected ObjectMapper json;

    protected static String uniqueUsername(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().substring(0, 8);
    }

    /** Registers a new user and returns the signed-in session. */
    protected MockHttpSession registerAndLogin(String username) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","displayName":"Mèo Con","password":"matkhau-an-toan",
                                 "grade":7,"guardianAcknowledged":true}
                                """.formatted(username)))
                .andExpect(status().isCreated())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    protected JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    protected UUID createTextAssignment(MockHttpSession session, String prompt) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/assignments").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of(
                                "grade", 7, "subject", "Ngữ văn", "title", "Cảm nhận bài ca dao",
                                "inputType", "TEXT", "promptText", prompt))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(body(result).get("id").asText());
    }
}
