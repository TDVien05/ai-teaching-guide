package com.aistudyguide.controller.auth;

import com.aistudyguide.dto.request.DeleteAccountRequest;
import com.aistudyguide.dto.request.UpdateProfileRequest;
import com.aistudyguide.dto.response.UserResponse;
import com.aistudyguide.security.AppUserPrincipal;
import com.aistudyguide.security.SecurityConfig;
import com.aistudyguide.services.auth.AccountService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    private final AccountService accounts;

    public MeController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    public UserResponse me(@AuthenticationPrincipal AppUserPrincipal principal) {
        return accounts.profile(principal.getId());
    }

    @PatchMapping
    public UserResponse update(@AuthenticationPrincipal AppUserPrincipal principal,
                               @Valid @RequestBody UpdateProfileRequest request) {
        return accounts.update(principal.getId(), request);
    }

    /** Deletes the account (password required again), then invalidates the session and cookie. */
    @DeleteMapping
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AppUserPrincipal principal,
                                       @Valid @RequestBody DeleteAccountRequest request,
                                       HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        accounts.delete(principal.getId(), request.password());

        HttpSession session = httpRequest.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        Cookie expired = new Cookie(SecurityConfig.SESSION_COOKIE, "");
        expired.setPath("/");
        expired.setMaxAge(0);
        expired.setHttpOnly(true);
        httpResponse.addCookie(expired);
        return ResponseEntity.noContent().build();
    }
}
