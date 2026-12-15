package com.aistudyguide.services.calendar;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * The HTTP calls to Google: OAuth token exchange and refresh, token revocation and the Calendar events API. One
 * attempt each, with timeouts; the caller decides what a failure means. Bodies, tokens and codes are never logged.
 */
@Component
public class GoogleCalendarClient {

    private static final Logger log = LoggerFactory.getLogger(GoogleCalendarClient.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(15);

    private final GoogleProperties properties;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
            .version(HttpClient.Version.HTTP_1_1).build();

    public GoogleCalendarClient(GoogleProperties properties) {
        this.properties = properties;
    }

    public record Tokens(String accessToken, String refreshToken) {
    }

    /** Exchanges the one-time code from the consent screen. The refresh token is null if Google sent none. */
    public Tokens exchangeCode(String code) {
        JsonNode json = form("token", properties.tokenUrl(), Map.of(
                "code", code, "client_id", properties.clientId(), "client_secret", properties.clientSecret(),
                "redirect_uri", properties.redirectUri(), "grant_type", "authorization_code"));
        return new Tokens(text(json, "access_token"), text(json, "refresh_token"));
    }

    /** A short-lived access token. {@code invalid_grant} means the link is gone for good. */
    public String refresh(String refreshToken) {
        return text(form("refresh", properties.tokenUrl(), Map.of(
                "refresh_token", refreshToken, "client_id", properties.clientId(),
                "client_secret", properties.clientSecret(), "grant_type", "refresh_token")), "access_token");
    }

    public void revoke(String token) {
        try {
            form("revoke", properties.revokeUrl(), Map.of("token", token));
        } catch (GoogleException e) {
            // Already revoked or expired: the goal (no access left) is met.
            log.info("Google revoke: {}", e.getMessage());
        }
    }

    /** Creates a recurring event in the teacher's primary calendar and returns its id. */
    public String insertEvent(String accessToken, Map<String, Object> event) {
        return text(api("insert", "POST", "/calendars/primary/events", accessToken, event), "id");
    }

    /** A missing event (404 or 410) counts as deleted. */
    public void deleteEvent(String accessToken, String eventId) {
        try {
            api("delete", "DELETE", "/calendars/primary/events/" + eventId, accessToken, null);
        } catch (GoogleException e) {
            if (!e.getMessage().contains("status=404") && !e.getMessage().contains("status=410")) throw e;
        }
    }

    private JsonNode form(String what, String url, Map<String, String> fields) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        fields.forEach(body::add);
        return call(what, () -> client().post().uri(url).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(body));
    }

    private JsonNode api(String what, String method, String path, String accessToken, Object body) {
        return call(what, () -> {
            RestClient.RequestBodySpec spec = client().method(org.springframework.http.HttpMethod.valueOf(method))
                    .uri(properties.apiBaseUrl() + path).header("Authorization", "Bearer " + accessToken);
            return body == null ? spec : spec.contentType(MediaType.APPLICATION_JSON).body(body);
        });
    }

    private JsonNode call(String what, java.util.function.Supplier<RestClient.RequestBodySpec> request) {
        long started = System.nanoTime();
        log.info("Google call: what={}", what);
        try {
            JsonNode json = request.get().retrieve().body(JsonNode.class);
            log.info("Google result: what={} status=ok durationMs={}", what, millisSince(started));
            return json;
        } catch (RestClientResponseException e) {
            boolean lost = e.getResponseBodyAsString().contains("invalid_grant");
            log.warn("Google result: what={} status={} reason={} durationMs={}", what, e.getStatusCode().value(),
                    reasonOf(e.getResponseBodyAsString()), millisSince(started));
            throw new GoogleException("status=" + e.getStatusCode().value(), lost);
        } catch (RestClientException e) {
            log.warn("Google result: what={} status=unreachable durationMs={}", what, millisSince(started));
            throw new GoogleException("unreachable", false);
        }
    }

    /** Google's short error code (such as "invalid" or "forbidden"), never its free-text message. */
    private static String reasonOf(String body) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"reason\"\\s*:\\s*\"([A-Za-z]{1,40})\"").matcher(body);
        return m.find() ? m.group(1) : "unknown";
    }

    private RestClient client() {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(TIMEOUT);
        return RestClient.builder().requestFactory(factory).build();
    }

    private static String text(JsonNode json, String field) {
        return json != null && json.hasNonNull(field) ? json.get(field).asText() : null;
    }

    private static long millisSince(long started) {
        return (System.nanoTime() - started) / 1_000_000;
    }
}
