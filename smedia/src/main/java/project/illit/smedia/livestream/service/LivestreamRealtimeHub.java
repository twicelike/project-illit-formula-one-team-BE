package project.illit.smedia.livestream.service;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import project.illit.smedia.common.exception.TooManyRequestsException;
import project.illit.smedia.livestream.dto.WebRtcSignalRequest;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class LivestreamRealtimeHub {

    private static final long SSE_TIMEOUT_MS = 30 * 60 * 1000L; // 30 minutes
    private static final int MAX_SUBSCRIBERS_PER_ROOM = 500;
    private static final int MAX_SUBSCRIBERS_PER_IP = 10;
    private static final long SSE_TICKET_TTL_SECONDS = 60L;

    public record SseTicket(Integer livestreamId, Integer userId, boolean isAdmin, Instant expiresAt) {
    }

    private final Map<Integer, Map<String, SseEmitter>> rooms = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> activeConnectionsByIp = new ConcurrentHashMap<>();
    private final Map<String, SseTicket> sseTickets = new ConcurrentHashMap<>();

    public String issueSseTicket(Integer livestreamId, Integer userId, boolean isAdmin) {
        purgeExpiredTickets();
        String token = UUID.randomUUID().toString().replace("-", "");
        sseTickets.put(token, new SseTicket(
                livestreamId,
                userId,
                isAdmin,
                Instant.now().plusSeconds(SSE_TICKET_TTL_SECONDS)
        ));
        return token;
    }

    public Optional<SseTicket> consumeSseTicket(String ticket, Integer expectedLivestreamId) {
        if (ticket == null || ticket.isBlank() || expectedLivestreamId == null) {
            return Optional.empty();
        }
        SseTicket entry = sseTickets.remove(ticket.trim());
        if (entry == null || entry.expiresAt().isBefore(Instant.now())) {
            return Optional.empty();
        }
        if (!expectedLivestreamId.equals(entry.livestreamId())) {
            return Optional.empty();
        }
        return Optional.of(entry);
    }

    private void purgeExpiredTickets() {
        Instant now = Instant.now();
        sseTickets.entrySet().removeIf(e -> e.getValue().expiresAt().isBefore(now));
    }

    public SseEmitter subscribe(Integer livestreamId, String rawClientId) {
        return subscribeWithIp(livestreamId, "unknown");
    }

    public SseEmitter subscribeWithIp(Integer livestreamId, String remoteIp) {
        String safeIp = (remoteIp != null && !remoteIp.isBlank()) ? remoteIp.trim() : "unknown";
        Map<String, SseEmitter> room = rooms.computeIfAbsent(livestreamId, ignored -> new ConcurrentHashMap<>());
        if (room.size() >= MAX_SUBSCRIBERS_PER_ROOM) {
            throw new TooManyRequestsException("Livestream room has reached maximum live capacity", 10L);
        }

        AtomicInteger ipCounter = activeConnectionsByIp.computeIfAbsent(safeIp, ignored -> new AtomicInteger(0));
        int currentIpConnections = ipCounter.incrementAndGet();
        if (currentIpConnections > MAX_SUBSCRIBERS_PER_IP) {
            ipCounter.decrementAndGet();
            throw new TooManyRequestsException("Too many concurrent live stream connections from your network", 10L);
        }

        // Server generates opaque peer clientId so clients cannot overwrite/kick existing subscribers
        String clientId = "peer-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        room.put(clientId, emitter);
        AtomicBoolean cleaned = new AtomicBoolean(false);

        Runnable cleanup = () -> {
            if (!cleaned.compareAndSet(false, true)) {
                return;
            }
            if (ipCounter.decrementAndGet() <= 0) {
                activeConnectionsByIp.remove(safeIp, ipCounter);
            }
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
