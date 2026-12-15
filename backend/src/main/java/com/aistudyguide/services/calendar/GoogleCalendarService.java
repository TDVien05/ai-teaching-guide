package com.aistudyguide.services.calendar;

import com.aistudyguide.common.exception.ApiException;
import com.aistudyguide.entity.calendar.TeacherGoogleLink;
import com.aistudyguide.entity.classroom.ClassSchedule;
import com.aistudyguide.repo.calendar.TeacherGoogleLinkRepository;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Links a teacher's Google account and keeps schedule events in their calendar. Nothing here is transactional: Google
 * is called outside any database transaction, and a failure never loses the schedule (it stays "not synced").
 */
@Service
public class GoogleCalendarService {

    private static final Logger log = LoggerFactory.getLogger(GoogleCalendarService.class);
    /** Only the right to create and edit events: no access to mail, contacts or other calendars' settings. */
    private static final String SCOPE = "https://www.googleapis.com/auth/calendar.events";

    private final GoogleProperties properties;
    private final GoogleCalendarClient client;
    private final TeacherGoogleLinkRepository links;
    private final TokenCipher cipher;

    public GoogleCalendarService(GoogleProperties properties, GoogleCalendarClient client,
                                 TeacherGoogleLinkRepository links) {
        this.properties = properties;
        this.client = client;
        this.links = links;
        this.cipher = properties.isConfigured() ? new TokenCipher(properties.tokenKey()) : null;
    }

    public boolean isConfigured() {
        return properties.isConfigured();
    }

    public boolean isLinked(UUID teacherId) {
        return isConfigured() && links.existsById(teacherId);
    }

    /** {@code state} is a random value the caller keeps in the session and checks when Google sends the teacher back. */
    public String authorizationUrl(String state) {
        requireConfigured();
        // access_type=offline and prompt=consent make Google return a refresh token every time.
        return properties.authUrl() + "?client_id=" + enc(properties.clientId())
                + "&redirect_uri=" + enc(properties.redirectUri()) + "&response_type=code&scope=" + enc(SCOPE)
                + "&access_type=offline&prompt=consent&state=" + enc(state);
    }

    public void link(UUID teacherId, String code) {
        requireConfigured();
        GoogleCalendarClient.Tokens tokens = client.exchangeCode(code);
        if (tokens.refreshToken() == null) throw new GoogleException("no refresh token", false);
        links.save(new TeacherGoogleLink(teacherId, cipher.encrypt(tokens.refreshToken())));
        log.info("Google account linked");
    }

    /** Revokes the grant and forgets it. Events already in the calendar stay there. */
    public void unlink(UUID teacherId) {
        links.findById(teacherId).ifPresent(link -> {
            if (cipher != null) {
                try {
                    client.revoke(cipher.decrypt(link.getRefreshTokenEnc()));
                } catch (RuntimeException e) {
                    log.warn("Google link could not be read for revoking");
                }
            }
            links.delete(link);
            log.info("Google account unlinked");
        });
    }

    /** A calendar session for one operation: one access token for any number of events. Empty when not linked. */
    public Optional<Calendar> open(UUID teacherId) {
        if (!isConfigured()) return Optional.empty();
        return links.findById(teacherId).flatMap(link -> {
            try {
                return Optional.of(new Calendar(client.refresh(cipher.decrypt(link.getRefreshTokenEnc()))));
            } catch (GoogleException e) {
                if (e.isLinkLost()) {
                    links.delete(link);
                    log.warn("Google link lost: the refresh token is no longer valid");
                }
                return Optional.empty();
            } catch (RuntimeException e) {
                log.warn("Google link could not be read");
                return Optional.empty();
            }
        });
    }

    public final class Calendar {
        private final String accessToken;

        private Calendar(String accessToken) {
            this.accessToken = accessToken;
        }

        /** The new event's id, or null when Google refused. */
        public String create(String className, ClassSchedule schedule) {
            try {
                return client.insertEvent(accessToken, ScheduleEvent.body(className, schedule));
            } catch (GoogleException e) {
                return null;
            }
        }

        /** Best effort: a stale event is better than a failed edit. */
        public void remove(String eventId) {
            try {
                client.deleteEvent(accessToken, eventId);
            } catch (GoogleException e) {
                log.warn("Google event could not be removed");
            }
        }
    }

    private void requireConfigured() {
        if (!isConfigured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "GOOGLE_NOT_CONFIGURED",
                    "Liên kết Google Calendar chưa được cấu hình. Thầy/cô hãy nhờ người quản trị thiết lập.");
        }
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
