package com.aistudyguide.controller.calendar;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** A real HTTP server that stands in for Google's token, revoke and Calendar endpoints. Tests only. */
class FakeGoogle {

    static final String REFRESH_TOKEN = "fake-refresh-token-value";

    private final HttpServer server;
    final List<String> eventBodies = Collections.synchronizedList(new ArrayList<>());
    final List<String> requests = Collections.synchronizedList(new ArrayList<>());
    /** Ids of the events that were actually deleted (a failing delete is not recorded). */
    final List<String> deletedEvents = Collections.synchronizedList(new ArrayList<>());
    private final AtomicInteger ids = new AtomicInteger();
    volatile boolean failEvents;
    /** When set, the token endpoint answers 500 (the request is still recorded as "token"). */
    volatile boolean failTokens;

    FakeGoogle() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/token", ex -> {
            String form = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            requests.add("token");
            if (failTokens) {
                reply(ex, 500, "{}");
            } else if (form.contains("grant_type=refresh_token")) {
                reply(ex, 200, "{\"access_token\":\"fake-access\",\"expires_in\":3600}");
            } else {
                reply(ex, 200, "{\"access_token\":\"fake-access\",\"refresh_token\":\"" + REFRESH_TOKEN + "\"}");
            }
        });
        server.createContext("/revoke", ex -> {
            requests.add("revoke");
            reply(ex, 200, "{}");
        });
        server.createContext("/calendar/v3/calendars/primary/events", ex -> {
            String method = ex.getRequestMethod();
            requests.add(method + " events");
            if (failEvents) {
                reply(ex, 500, "{}");
            } else if (method.equals("POST")) {
                eventBodies.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                reply(ex, 200, "{\"id\":\"event-" + ids.incrementAndGet() + "\"}");
            } else {
                deletedEvents.add(ex.getRequestURI().getPath().replaceAll(".*/", ""));
                ex.sendResponseHeaders(204, -1);
                ex.close();
            }
        });
        server.start();
    }

    String base() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    void stop() {
        server.stop(0);
    }

    private static void reply(HttpExchange ex, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }
}
