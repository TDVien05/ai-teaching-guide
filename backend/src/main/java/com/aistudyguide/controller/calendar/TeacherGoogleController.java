package com.aistudyguide.controller.calendar;

import com.aistudyguide.dto.response.GoogleConnectResponse;
import com.aistudyguide.dto.response.GoogleStatusResponse;
import com.aistudyguide.security.AppUserPrincipal;
import com.aistudyguide.services.calendar.GoogleCalendarService;
import com.aistudyguide.services.calendar.GoogleException;
import jakarta.servlet.http.HttpSession;
import java.net.URI;
import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Linking the teacher's Google account (the roles are enforced by path in SecurityConfig). */
@RestController
@RequestMapping("/api/v1/teacher/google")
public class TeacherGoogleController {

    private static final String STATE = "google-oauth-state";
    private final SecureRandom random = new SecureRandom();
    private final GoogleCalendarService google;

    public TeacherGoogleController(GoogleCalendarService google) {
        this.google = google;
    }

    @GetMapping("/status")
    public GoogleStatusResponse status(@AuthenticationPrincipal AppUserPrincipal principal) {
        return new GoogleStatusResponse(google.isConfigured(), google.isLinked(principal.getId()));
    }

    /** The browser has to navigate to this URL itself: a fetch could not follow Google's consent screen. */
    @GetMapping("/connect")
    public GoogleConnectResponse connect(HttpSession session) {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        String state = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        session.setAttribute(STATE, state);
        return new GoogleConnectResponse(google.authorizationUrl(state));
    }

    /** Google sends the browser back here. The answer is a redirect to the schedule page, never JSON. */
    @GetMapping("/callback")
    public ResponseEntity<Void> callback(@AuthenticationPrincipal AppUserPrincipal principal, HttpSession session,
                                         @RequestParam(required = false) String code,
                                         @RequestParam(required = false) String state) {
        Object expected = session.getAttribute(STATE);
        session.removeAttribute(STATE);
        boolean ok = false;
        if (code != null && expected != null && expected.equals(state)) {
            try {
                google.link(principal.getId(), code);
                ok = true;
            } catch (GoogleException e) {
                // The page shows the error; the cause is already in the log.
            }
        }
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, URI.create("/teacher/schedule?google=" + (ok ? "connected" : "error")).toString())
                .build();
    }

    /** Revokes Google's access. Events already created stay in the teacher's calendar. */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlink(@AuthenticationPrincipal AppUserPrincipal principal) {
        google.unlink(principal.getId());
    }
}
