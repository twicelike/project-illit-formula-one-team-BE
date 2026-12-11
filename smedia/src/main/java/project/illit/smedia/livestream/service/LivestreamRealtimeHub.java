package project.illit.smedia.livestream.service;

import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import project.illit.smedia.common.exception.TooManyRequestsException;
import project.illit.smedia.livestream.dto.WebRtcSignalRequest;

import java.io.IOException;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;

@Component
public class LivestreamRealtimeHub {

    private static final long SSE_TIMEOUT_MS = 30 * 60 * 1000L; // 30 minutes
    private static final int MAX_SUBSCRIBERS_PER_ROOM = 500;
    private static final int MAX_SUBSCRIBERS_PER_IP = 10;
    private static final long SSE_TICKET_TTL_SECONDS = 60L;

    public record SseTicket(Integer livestreamId, Integer userId, boolean isAdmin, Instant expiresAt) {
    }

    public record ViewerSnapshot(int activeViewers, int peakViewers, int totalViews) {
    }

    private record Subscriber(String clientId, String viewerKey, SseEmitter emitter, Runnable cleanup) {
    }

    private final Map<Integer, Map<String, Subscriber>> rooms = new ConcurrentHashMap<>();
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
        return subscribe(
                livestreamId,
                remoteIp,
                null,
                active -> new ViewerSnapshot(active, active, active),
                remaining -> new ViewerSnapshot(remaining, remaining, remaining)
        );
    }

    public SseEmitter subscribe(
            Integer livestreamId,
            String remoteIp,
            String rawViewerKey,
            IntFunction<ViewerSnapshot> onJoinSnapshot,
            IntFunction<ViewerSnapshot> onLeaveSnapshot
    ) {
        String safeIp = (remoteIp != null && !remoteIp.isBlank()) ? remoteIp.trim() : "unknown";
        Map<String, Subscriber> room = rooms.computeIfAbsent(livestreamId, ignored -> new ConcurrentHashMap<>());
        if (room.size() >= MAX_SUBSCRIBERS_PER_ROOM) {
            throw new TooManyRequestsException("Livestream room has reached maximum live capacity", 10L);
        }

        AtomicInteger ipCounter = activeConnectionsByIp.computeIfAbsent(safeIp, ignored -> new AtomicInteger(0));
        int currentIpConnections = ipCounter.incrementAndGet();
        if (currentIpConnections > MAX_SUBSCRIBERS_PER_IP) {
            ipCounter.decrementAndGet();
            throw new TooManyRequestsException("Too many concurrent live stream connections from your network", 10L);
        }

        String clientId = "peer-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String resolvedViewerKey = (rawViewerKey != null && !rawViewerKey.isBlank())
                ? rawViewerKey.trim()
                : "conn:" + clientId;

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        AtomicBoolean cleaned = new AtomicBoolean(false);

        Runnable[] cleanupHolder = new Runnable[1];
        Runnable cleanup = () -> {
            if (!cleaned.compareAndSet(false, true)) {
                return;
            }
            if (ipCounter.decrementAndGet() <= 0) {
                activeConnectionsByIp.remove(safeIp, ipCounter);
            }
            Map<String, Subscriber> currentRoom = rooms.get(livestreamId);
            if (currentRoom != null) {
                currentRoom.entrySet().removeIf(e -> e.getKey().equals(clientId) && e.getValue().emitter() == emitter);
                int remaining = countDistinctViewers(currentRoom);
                if (currentRoom.isEmpty()) {
                    rooms.remove(livestreamId, currentRoom);
                } else {
                    ViewerSnapshot leaveSnap = onLeaveSnapshot != null
                            ? onLeaveSnapshot.apply(remaining)
                            : new ViewerSnapshot(remaining, remaining, remaining);
                    broadcast(livestreamId, "VIEWER_COUNT", Map.of(
                            "livestreamId", livestreamId,
                            "activeViewers", leaveSnap.activeViewers(),
                            "peakViewers", leaveSnap.peakViewers(),
                            "totalViews", leaveSnap.totalViews()
                    ));
                }
            }
        };
        cleanupHolder[0] = cleanup;

        Subscriber subscriber = new Subscriber(clientId, resolvedViewerKey, emitter, cleanupHolder[0]);
        room.put(clientId, subscriber);

        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ex -> cleanup.run());

        int activeCount = getActiveViewers(livestreamId);
        ViewerSnapshot joinSnap = onJoinSnapshot != null
                ? onJoinSnapshot.apply(activeCount)
                : new ViewerSnapshot(activeCount, activeCount, activeCount);

        try {
            emitter.send(SseEmitter.event()
                    .name("CONNECTED")
                    .data(Map.of(
                            "clientId", clientId,
                            "livestreamId", livestreamId,
                            "activeViewers", joinSnap.activeViewers(),
                            "peakViewers", joinSnap.peakViewers(),
                            "totalViews", joinSnap.totalViews()
                    ), MediaType.APPLICATION_JSON));
        } catch (IOException ex) {
            cleanup.run();
            return emitter;
        }

        broadcast(livestreamId, "VIEWER_COUNT", Map.of(
                "livestreamId", livestreamId,
                "activeViewers", joinSnap.activeViewers(),
                "peakViewers", joinSnap.peakViewers(),
                "totalViews", joinSnap.totalViews()
        ));

        return emitter;
    }

    public int getActiveViewers(Integer livestreamId) {
        if (livestreamId == null) {
            return 0;
        }
        Map<String, Subscriber> room = rooms.get(livestreamId);
        return countDistinctViewers(room);
    }

    Set<String> getRoomClientIds(Integer livestreamId) {
        Map<String, Subscriber> room = rooms.get(livestreamId);
        return room != null ? Set.copyOf(room.keySet()) : Set.of();
    }

    private int countDistinctViewers(Map<String, Subscriber> room) {
        if (room == null || room.isEmpty()) {
            return 0;
        }
        Set<String> distinctKeys = new HashSet<>(room.size());
        for (Subscriber sub : room.values()) {
            String key = (sub.viewerKey() != null && !sub.viewerKey().isBlank())
                    ? sub.viewerKey()
                    : sub.clientId();
            distinctKeys.add(key);
        }
        return distinctKeys.size();
    }

    public void leave(Integer livestreamId, String clientId) {
        if (livestreamId == null || clientId == null || clientId.isBlank()) {
            return;
        }
        Map<String, Subscriber> room = rooms.get(livestreamId);
        if (room == null) {
            return;
        }
        Subscriber sub = room.get(clientId.trim());
        if (sub == null) {
            return;
        }
        try {
            sub.emitter().complete();
        } catch (Exception ignored) {
        }
        sub.cleanup().run();
    }

    @Scheduled(fixedRate = 15000)
    public void sendHeartbeats() {
        for (Map<String, Subscriber> room : List.copyOf(rooms.values())) {
            for (Subscriber sub : List.copyOf(room.values())) {
                try {
                    sub.emitter().send(SseEmitter.event().comment("ping"));
                } catch (Exception ex) {
                    sub.cleanup().run();
                }
            }
        }
    }

    public void broadcast(Integer livestreamId, String eventName, Object payload) {
        Map<String, Subscriber> room = rooms.get(livestreamId);
        if (room == null || room.isEmpty()) {
            return;
        }
        for (Subscriber sub : List.copyOf(room.values())) {
            try {
                sub.emitter().send(SseEmitter.event()
                        .name(eventName)
                        .data(payload, MediaType.APPLICATION_JSON));
            } catch (Exception ex) {
                sub.cleanup().run();
            }
        }
    }

    public void closeRoom(Integer livestreamId) {
        Map<String, Subscriber> removed = rooms.remove(livestreamId);
        if (removed == null || removed.isEmpty()) {
            return;
        }
        for (Subscriber sub : removed.values()) {
            try {
                sub.emitter().complete();
            } catch (Exception ignored) {
            }
        }
    }

    public void sendSignal(Integer livestreamId, WebRtcSignalRequest signal) {
        Map<String, Subscriber> room = rooms.get(livestreamId);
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
            Subscriber targetSub = room.get(target);
            if (targetSub != null) {
                try {
                    targetSub.emitter().send(SseEmitter.event()
                            .name("WEBRTC_SIGNAL")
                            .data(eventPayload, MediaType.APPLICATION_JSON));
                    return;
                } catch (Exception ex) {
                    targetSub.cleanup().run();
                }
            }
        }

        for (Subscriber sub : List.copyOf(room.values())) {
            if (!sub.clientId().equals(signal.senderId())) {
                try {
                    sub.emitter().send(SseEmitter.event()
                            .name("WEBRTC_SIGNAL")
                            .data(eventPayload, MediaType.APPLICATION_JSON));
                } catch (Exception ex) {
                    sub.cleanup().run();
                }
            }
        }
    }
}
