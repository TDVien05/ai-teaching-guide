package com.aistudyguide.services.llm;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LlmPropertiesTest {

    @Test
    void configuredOnlyWhenKeyAndModelPresent() {
        assertThat(props("", "").isConfigured()).isFalse();
        assertThat(props("sk-or-test", "").isConfigured()).isFalse();
        assertThat(props("", "provider/model").isConfigured()).isFalse();
        assertThat(props("sk-or-test", "provider/model").isConfigured()).isTrue();
    }

    @Test
    void toStringNeverLeaksApiKey() {
        assertThat(props("sk-or-very-secret", "provider/model").toString())
                .doesNotContain("sk-or-very-secret")
                .contains("***");
    }

    @Test
    void unavailableErrorDistinguishesMissingConfiguration() {
        assertThat(new LlmAvailability(props("", "")).unavailable().getCode()).isEqualTo("LLM_NOT_CONFIGURED");
        assertThat(new LlmAvailability(props("k", "m")).unavailable().getCode()).isEqualTo("LLM_NOT_IMPLEMENTED");
    }

    private static LlmProperties props(String key, String model) {
        return new LlmProperties(key, model, "https://openrouter.ai/api/v1", 45, 1200, 30, "deny");
    }
}
