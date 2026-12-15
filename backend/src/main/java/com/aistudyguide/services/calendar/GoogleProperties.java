package com.aistudyguide.services.calendar;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * Google Calendar linking. Every value may be empty: the app still starts and the schedule works without Google.
 * The URLs are properties only so tests can point them at a fake server. Never log {@code clientSecret} or
 * {@code tokenKey}, nor return them from the API.
 *
 * @param tokenKey the secret that encrypts refresh tokens at rest; changing it unlinks every teacher
 */
@ConfigurationProperties(prefix = "app.google")
public record GoogleProperties(
        String clientId,
        String clientSecret,
        String redirectUri,
        String tokenKey,
        String authUrl,
        String tokenUrl,
        String revokeUrl,
        String apiBaseUrl) {

    public boolean isConfigured() {
        return StringUtils.hasText(clientId) && StringUtils.hasText(clientSecret)
                && StringUtils.hasText(redirectUri) && StringUtils.hasText(tokenKey);
    }
}
