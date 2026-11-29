package com.aistudyguide.controller.attachment;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aistudyguide.IntegrationTestBase;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

abstract class AttachmentTestSupport extends IntegrationTestBase {

    protected UUID createFileAssignment(MockHttpSession session, String inputType) throws Exception {
        String body = json.writeValueAsString(Map.of("grade", 8, "subject", "Ngữ văn", "title", "Bài từ tệp",
                "inputType", inputType));
        return UUID.fromString(body(mvc.perform(post("/api/v1/assignments").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn()).get("id").asText());
    }

    protected ResultActions upload(MockHttpSession session, UUID assignmentId, byte[] bytes, String filename,
                                   String declaredType) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", filename, declaredType, bytes);
        return mvc.perform(multipart("/api/v1/assignments/{id}/attachments", assignmentId).file(file)
                .with(csrf()).session(session));
    }

    /** Polls the confirmation screen until no file is still processing (processing runs in the background). */
    protected JsonNode awaitExtraction(MockHttpSession session, UUID assignmentId) throws Exception {
        long deadline = System.currentTimeMillis() + 60_000;
        while (true) {
            JsonNode view = body(mvc.perform(get("/api/v1/assignments/{id}/extraction", assignmentId).session(session))
                    .andExpect(status().isOk()).andReturn());
            if (!view.get("processing").asBoolean()) {
                return view;
            }
            if (System.currentTimeMillis() > deadline) {
                throw new AssertionError("extraction did not finish: " + view);
            }
            Thread.sleep(200);
        }
    }
}
