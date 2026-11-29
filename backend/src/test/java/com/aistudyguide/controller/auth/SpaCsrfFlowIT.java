package com.aistudyguide.controller.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aistudyguide.IntegrationTestBase;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MvcResult;

/**
 * The SPA's real CSRF flow (XSRF-TOKEN cookie -> X-XSRF-TOKEN header), without the {@code csrf()} post-processor.
 * Needs its own context because spring-security-test's {@code csrf()} wraps the shared CsrfTokenRepository.
 */
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class SpaCsrfFlowIT extends IntegrationTestBase {

    @Test
    void cookieToHeaderFlowAcceptsWritesAndRejectsMismatch() throws Exception {
        MvcResult csrfResult = mvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isNoContent())
                .andReturn();
        String setCookie = csrfResult.getResponse().getHeaders("Set-Cookie").stream()
                .filter(h -> h.startsWith("XSRF-TOKEN="))
                .findFirst()
                .orElseThrow(() -> new AssertionError("XSRF-TOKEN cookie missing"));
        // The cookie must be readable by JS (not HttpOnly) so the SPA can send it back in a header.
        assertThat(setCookie).doesNotContainIgnoringCase("HttpOnly");
        Cookie xsrf = new Cookie("XSRF-TOKEN", setCookie.substring("XSRF-TOKEN=".length()).split(";")[0]);
        String body = """
                {"username":"%s","displayName":"Cáo","password":"matkhau-an-toan","grade":6,
                 "guardianAcknowledged":true}
                """.formatted(uniqueUsername("spa"));

        mvc.perform(post("/api/v1/auth/register").cookie(xsrf).header("X-XSRF-TOKEN", "sai-token")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/v1/auth/register").cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
    }
}
