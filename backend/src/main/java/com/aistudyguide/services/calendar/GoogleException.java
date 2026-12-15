package com.aistudyguide.services.calendar;

/** A failed call to Google. The message holds only a status or a fixed reason, never a token or a response body. */
public class GoogleException extends RuntimeException {

    private final boolean linkLost;

    public GoogleException(String message, boolean linkLost) {
        super(message);
        this.linkLost = linkLost;
    }

    /** Google no longer accepts the stored refresh token (revoked, expired, or the app is still in testing). */
    public boolean isLinkLost() {
        return linkLost;
    }
}
