package com.aistudyguide.dto.response;

/** {@code configured}: the server has the Google settings; {@code linked}: this teacher connected an account. */
public record GoogleStatusResponse(boolean configured, boolean linked) {
}
