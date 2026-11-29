package com.aistudyguide.services.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class LoginAttemptLimiterTest {

    static final class MutableClock extends Clock {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @Test
    void blocksAfterMaxFailuresAndResetsAfterWindow() {
        MutableClock clock = new MutableClock();
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(clock);

        for (int i = 0; i < LoginAttemptLimiter.MAX_FAILURES - 1; i++) {
            limiter.recordFailure("HocSinh");
        }
        assertThat(limiter.isBlocked("hocsinh")).isFalse();
        limiter.recordFailure("hocsinh");
        assertThat(limiter.isBlocked("HOCSINH")).isTrue();

        clock.now = clock.now.plus(LoginAttemptLimiter.WINDOW).plus(Duration.ofSeconds(1));
        assertThat(limiter.isBlocked("hocsinh")).isFalse();
    }

    @Test
    void successClearsFailures() {
        LoginAttemptLimiter limiter = new LoginAttemptLimiter(new MutableClock());
        for (int i = 0; i < LoginAttemptLimiter.MAX_FAILURES - 1; i++) {
            limiter.recordFailure("a");
        }
        limiter.recordSuccess("a");
        limiter.recordFailure("a");
        assertThat(limiter.isBlocked("a")).isFalse();
    }
}
