package com.aistudyguide.auth;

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
 * Luồng CSRF thật của SPA (cookie XSRF-TOKEN -> header X-XSRF-TOKEN), không dùng post-processor {@code csrf()}.
 * Cần context riêng vì {@code csrf()} của spring-security-test bọc lại CsrfTokenRepository dùng chung.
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
        // Cookie phải đọc được bởi JS (không HttpOnly) để SPA gửi lại qua header.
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
