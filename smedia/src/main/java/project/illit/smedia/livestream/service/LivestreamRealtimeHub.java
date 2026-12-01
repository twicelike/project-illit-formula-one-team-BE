package project.illit.smedia.livestream.service;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import project.illit.smedia.livestream.dto.WebRtcSignalRequest;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class LivestreamRealtimeHub {

    private static final long SSE_TIMEOUT_MS = 30 * 60 * 1000L; // 30 minutes

    private final Map<Integer, Map<String, SseEmitter>> rooms = new ConcurrentHashMap<>();

    public SseEmitter subscribe(Integer livestreamId, String rawClientId) {
        String clientId = (rawClientId != null && !rawClientId.isBlank())
                ? rawClientId.trim()
                : "viewer-" + UUID.randomUUID().toString().substring(0, 8);

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        Map<String, SseEmitter> room = rooms.computeIfAbsent(livestreamId, ignored -> new ConcurrentHashMap<>());
        SseEmitter previous = room.put(clientId, emitter);
        if (previous != null) {
            try {
                previous.complete();
            } catch (Exception ignored) {
            }
        }

        Runnable cleanup = () -> {
            Map<String, SseEmitter> currentRoom = rooms.get(livestreamId);
            if (currentRoom != null) {
                currentRoom.remove(clientId, emitter);
                int remaining = currentRoom.size();
                if (remaining == 0) {
                    rooms.remove(livestreamId, currentRoom);
                } else {
                    broadcast(livestreamId, "VIEWER_COUNT", Map.of(
                            "livestreamId", livestreamId,
                            "activeViewers", remaining
                    ));
                }
            }
        };

        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ex -> cleanup.run());

        int activeCount = room.size();
        try {
            emitter.send(SseEmitter.event()
                    .name("CONNECTED")
                    .data(Map.of(
                            "clientId", clientId,
                            "livestreamId", livestreamId,
                            "activeViewers", activeCount
                    ), MediaType.APPLICATION_JSON));
        } catch (IOException ex) {
            cleanup.run();
            return emitter;
        }

        broadcast(livestreamId, "VIEWER_COUNT", Map.of(
                "livestreamId", livestreamId,
                "activeViewers", activeCount
        ));

        return emitter;
    }

    public int getActiveViewers(Integer livestreamId) {
        Map<String, SseEmitter> room = rooms.get(livestreamId);
        return room != null ? room.size() : 0;
    }

    public void broadcast(Integer livestreamId, String eventName, Object payload) {
        Map<String, SseEmitter> room = rooms.get(livestreamId);
        if (room == null || room.isEmpty()) {
            return;
        }
        room.forEach((clientId, emitter) -> {
            try {
                emitter.send(SseEmitter.event()
                        .name(eventName)
                        .data(payload, MediaType.APPLICATION_JSON));
            } catch (Exception ex) {
                room.remove(clientId, emitter);
            }
        });
    }

    public void closeRoom(Integer livestreamId) {
        Map<String, SseEmitter> removed = rooms.remove(livestreamId);
        if (removed == null || removed.isEmpty()) {
            return;
        }
        removed.values().forEach(emitter -> {
            try {
                emitter.complete();
            } catch (Exception ignored) {
            }
        });
    }

    public void sendSignal(Integer livestreamId, WebRtcSignalRequest signal) {
        Map<String, SseEmitter> room = rooms.get(livestreamId);
        if (room == null || room.isEmpty()) {
            return;
        }

        Map<String, Object> eventPayload = Map.of(
                "type", signal.type(),
                "senderId", signal.senderId(),
                "targetId", signal.targetId() != null ? signal.targetId() : "",
                "payload", signal.payload() != null ? signal.payload() : Map.of()
        );

        String target = signal.targetId();
        if (target != null && !target.isBlank() && room.containsKey(target)) {
            SseEmitter targetEmitter = room.get(target);
            if (targetEmitter != null) {
                try {
                    targetEmitter.send(SseEmitter.event()
                            .name("WEBRTC_SIGNAL")
                            .data(eventPayload, MediaType.APPLICATION_JSON));
                    return;
                } catch (Exception ex) {
                    room.remove(target, targetEmitter);
                }
            }
        }

        // Otherwise broadcast to all peers except sender
        room.forEach((clientId, emitter) -> {
            if (!clientId.equals(signal.senderId())) {
                try {
                    emitter.send(SseEmitter.event()
                            .name("WEBRTC_SIGNAL")
                            .data(eventPayload, MediaType.APPLICATION_JSON));
                } catch (Exception ex) {
                    room.remove(clientId, emitter);
                }
            }
        });
    }
}
