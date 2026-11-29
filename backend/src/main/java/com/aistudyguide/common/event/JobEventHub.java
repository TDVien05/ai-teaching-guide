package com.aistudyguide.common.event;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Per-user SSE channel for background work; disconnected clients can reconnect and refresh persisted state. */
@Component
public class JobEventHub {
    private final Map<UUID, Map<UUID, SseEmitter>> listeners = new ConcurrentHashMap<>();

    public SseEmitter subscribe(UUID userId) {
        UUID id = UUID.randomUUID();
        SseEmitter emitter = new SseEmitter(0L);
        listeners.computeIfAbsent(userId, ignored -> new ConcurrentHashMap<>()).put(id, emitter);
        Runnable remove = () -> {
            Map<UUID, SseEmitter> userListeners = listeners.get(userId);
            if (userListeners != null) userListeners.remove(id);
        };
        emitter.onCompletion(remove);
        emitter.onTimeout(() -> { remove.run(); emitter.complete(); });
        emitter.onError(error -> remove.run());
        try { emitter.send(SseEmitter.event().name("ready").data(Map.of("connected", true))); }
        catch (IOException e) { remove.run(); }
        return emitter;
    }

    public void publish(UUID userId, String event, Object data) {
        Map<UUID, SseEmitter> userListeners = listeners.get(userId);
        if (userListeners == null) return;
        userListeners.forEach((id, emitter) -> {
            try { emitter.send(SseEmitter.event().name(event).data(data)); }
            catch (IOException e) { userListeners.remove(id); emitter.complete(); }
        });
    }

    @Scheduled(fixedRate = 20000)
    public void heartbeat() {
        listeners.forEach((userId, userListeners) -> userListeners.forEach((id, emitter) -> {
            try { emitter.send(SseEmitter.event().name("heartbeat").data("ok")); }
            catch (IOException e) { userListeners.remove(id); emitter.complete(); }
        }));
    }
}
