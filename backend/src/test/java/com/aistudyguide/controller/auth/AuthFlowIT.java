package com.aistudyguide.controller.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aistudyguide.IntegrationTestBase;
import com.aistudyguide.entity.auth.User;
import com.aistudyguide.repo.auth.ConsentRecordRepository;
import com.aistudyguide.repo.auth.UserRepository;
import com.aistudyguide.services.auth.LoginAttemptLimiter;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;

class AuthFlowIT extends IntegrationTestBase {

    @Autowired
    UserRepository users;

    @Autowired
    ConsentRecordRepository consents;

    @Test
    void registerLogsInAndStoresUnverifiedConsentPlaceholders() throws Exception {
        String username = uniqueUsername("hs");
        MockHttpSession session = registerAndLogin(username);

        mvc.perform(get("/api/v1/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.displayName").value("Mèo Con"))
                .andExpect(jsonPath("$.grade").value(7))
                .andExpect(jsonPath("$.profileComplete").value(true))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        User user = users.findByUsernameIgnoreCase(username).orElseThrow();
        assertThat(user.getPasswordHash()).startsWith("$2");
        assertThat(consents.findByUserId(user.getId()))
                .hasSize(2)
                .allSatisfy(c -> assertThat(c.getVerifiedAt()).isNull());
    }

    @Test
    void registerWithOnlyCredentialsLeavesTheProfileToCompleteAfterSignIn() throws Exception {
        String username = uniqueUsername("nhanh");
        MvcResult result = mvc.perform(post("/api/v1/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"matkhau-an-toan","guardianAcknowledged":true}
                                """.formatted(username)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.displayName").value(username))
                .andExpect(jsonPath("$.grade").value(nullValue()))
                .andExpect(jsonPath("$.profileComplete").value(false))
                .andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);

        mvc.perform(patch("/api/v1/me").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Sóc Nâu\",\"grade\":8}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grade").value(8))
                .andExpect(jsonPath("$.profileComplete").value(true));
    }

    @Test
    void registerRequiresGuardianAcknowledgementAndValidatesInVietnamese() throws Exception {
        mvc.perform(post("/api/v1/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","displayName":"A","password":"12345678","grade":10,
                                 "guardianAcknowledged":false}
                                """.formatted(uniqueUsername("x"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.grade").value("Lớp phải từ 6 đến 9."))
                .andExpect(jsonPath("$.fieldErrors.guardianAcknowledged").exists())
                .andExpect(jsonPath("$.requestId").isNotEmpty());
    }

    @Test
    void duplicateUsernameIsRejectedCaseInsensitively() throws Exception {
        String username = uniqueUsername("dup");
        registerAndLogin(username);
        mvc.perform(post("/api/v1/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","displayName":"B","password":"matkhau-an-toan","grade":8,
                                 "guardianAcknowledged":true}
                                """.formatted(username.toUpperCase())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("USERNAME_TAKEN"));
    }

    @Test
    void loginWithWrongPasswordReturnsGeneric401() throws Exception {
        String username = uniqueUsername("login");
        registerAndLogin(username);
        mvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"sai-mat-khau\"}".formatted(username)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

        MvcResult ok = mvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"matkhau-an-toan\"}".formatted(username)))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) ok.getRequest().getSession(false);
        mvc.perform(get("/api/v1/me").session(session)).andExpect(status().isOk());
    }

    @Test
    void repeatedFailuresAreRateLimited() throws Exception {
        String username = uniqueUsername("brute");
        registerAndLogin(username);
        for (int i = 0; i < LoginAttemptLimiter.MAX_FAILURES; i++) {
            mvc.perform(post("/api/v1/auth/login").with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"username\":\"%s\",\"password\":\"sai-%d\"}".formatted(username, i)));
        }
        mvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"matkhau-an-toan\"}".formatted(username)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_LOGIN_ATTEMPTS"));
    }

    @Test
    void protectedEndpointsReturnJson401WhenAnonymous() throws Exception {
        mvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.message").value("Em cần đăng nhập để tiếp tục."));
    }

    @Test
    void writesWithoutCsrfTokenAreRejected() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("csrf"));
        mvc.perform(patch("/api/v1/me").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Tên mới\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    @Test
    void updateProfileAndLogout() throws Exception {
        MockHttpSession session = registerAndLogin(uniqueUsername("upd"));
        mvc.perform(patch("/api/v1/me").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Sóc Nâu\",\"grade\":9}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Sóc Nâu"))
                .andExpect(jsonPath("$.grade").value(9));

        mvc.perform(post("/api/v1/auth/logout").with(csrf()).session(session))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/me").session(session))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void deleteAccountRequiresPasswordAndRemovesData() throws Exception {
        String username = uniqueUsername("del");
        MockHttpSession session = registerAndLogin(username);
        createTextAssignment(session, "Tìm hai số biết tổng và tỉ số của chúng.");
        UUID userId = users.findByUsernameIgnoreCase(username).orElseThrow().getId();

        mvc.perform(delete("/api/v1/me").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"khong-dung\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_MISMATCH"));

        mvc.perform(delete("/api/v1/me").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"matkhau-an-toan\"}"))
                .andExpect(status().isNoContent());

        assertThat(users.findById(userId)).isEmpty();
        assertThat(consents.findByUserId(userId)).isEmpty();
    }
}
