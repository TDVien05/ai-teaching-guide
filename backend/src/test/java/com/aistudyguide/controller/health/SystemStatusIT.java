package com.aistudyguide.controller.health;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aistudyguide.IntegrationTestBase;
import org.junit.jupiter.api.Test;

class SystemStatusIT extends IntegrationTestBase {

    @Test
    void statusIsPublicAndDoesNotRequireLlmKey() throws Exception {
        mvc.perform(get("/api/v1/system/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.llmConfigured").value(false))
                .andExpect(jsonPath("$.language").value("vi-VN"))
                .andExpect(jsonPath("$.model").doesNotExist())
                .andExpect(jsonPath("$.apiKey").doesNotExist());
    }

    @Test
    void readinessProbeIsUpWithoutOpenRouter() throws Exception {
        mvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void responsesCarryRequestId() throws Exception {
        mvc.perform(get("/api/v1/system/status"))
                .andExpect(result -> org.assertj.core.api.Assertions
                        .assertThat(result.getResponse().getHeader("X-Request-Id")).isNotBlank());
    }
}
