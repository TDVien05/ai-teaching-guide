package com.aistudyguide.services.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Simple per-username protection against password guessing, kept in memory (one backend instance in the Compose MVP).
 * After {@value #MAX_FAILURES} failures within {@link #WINDOW}, login is locked until the window ends.
 */
@Component
public class LoginAttemptLimiter {

    public static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int MAX_TRACKED = 10_000;

    private record Window(Instant start, int failures) {
    }

    private final Map<String, Window> attempts = new ConcurrentHashMap<>();
    private final Clock clock;

    public LoginAttemptLimiter() {
        this(Clock.systemUTC());
    }

    LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    public boolean isBlocked(String username) {
        Window window = attempts.get(key(username));
        return window != null && !expired(window) && window.failures() >= MAX_FAILURES;
    }

    public void recordFailure(String username) {
        if (attempts.size() > MAX_TRACKED) {
            attempts.values().removeIf(this::expired);
        }
        attempts.compute(key(username), (k, w) ->
                w == null || expired(w) ? new Window(clock.instant(), 1) : new Window(w.start(), w.failures() + 1));
    }

    public void recordSuccess(String username) {
        attempts.remove(key(username));
    }

    private boolean expired(Window window) {
        return window.start().plus(WINDOW).isBefore(clock.instant());
    }

    private static String key(String username) {
        return username.trim().toLowerCase(Locale.ROOT);
    }
}
