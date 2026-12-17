
package com.oj.rc.service;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
public class SseService {

    private final Map<String, SseEmitter> connections =
            new ConcurrentHashMap<>();

    private final Map<String, Map<String, Object>> pendingEvents =
            new ConcurrentHashMap<>();

    public SseEmitter registerConnection(String submissionId) {

        // If the result arrived before the frontend connected,
        // return it immediately.
        Map<String, Object> pending = pendingEvents.remove(submissionId);

        SseEmitter emitter = new SseEmitter(15_000L);

        if (pending != null) {
            try {
                emitter.send(SseEmitter.event()
                        .name("result")
                        .data(pending));
                emitter.complete();
            } catch (IOException exception) {
                emitter.completeWithError(exception);
            }
            return emitter;
        }

        connections.put(submissionId, emitter);

        emitter.onCompletion(() -> connections.remove(submissionId, emitter));
        emitter.onTimeout(() -> {
            connections.remove(submissionId, emitter);

            try {
                emitter.send(SseEmitter.event()
                        .name("result")
                        .data(Map.of(
                                "status", "timeout",
                                "message", "No response received"
                        )));
            } catch (IOException ignored) {
                // The client may already have disconnected.
            }

            emitter.complete();
        });

        emitter.onError(error -> connections.remove(submissionId, emitter));

        return emitter;
    }

    public void sendEvent(String submissionId, Map<String, Object> data) {

        SseEmitter emitter = connections.remove(submissionId);

        if (emitter == null) {
            pendingEvents.put(submissionId, data);
            return;
        }

        try {
            emitter.send(SseEmitter.event()
                    .name("result")
                    .data(data));

            emitter.complete();

        } catch (IOException exception) {
            emitter.completeWithError(exception);
        }
    }
}
