package project.illit.smedia.notification.service;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import project.illit.smedia.common.exception.TooManyRequestsException;
import project.illit.smedia.notification.dto.NotificationResponse;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class NotificationRealtimeHub {

    private static final long SSE_TIMEOUT_MS = 30 * 60 * 1000L; // 30 minutes
    private static final long SSE_TICKET_TTL_SECONDS = 60L;
    private static final int MAX_CONNECTIONS_PER_USER = 5;
    private static final int MAX_CONNECTIONS_PER_IP = 15;

    private record SseTicket(Integer userId, Instant expiresAt) {
    }

    private final Map<Integer, Map<String, SseEmitter>> subscribersByUser = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> activeConnectionsByIp = new ConcurrentHashMap<>();
    private final Map<String, SseTicket> sseTickets = new ConcurrentHashMap<>();

    public String issueTicket(Integer userId) {
        purgeExpiredTickets();
        String token = UUID.randomUUID().toString().replace("-", "");
        sseTickets.put(token, new SseTicket(userId, Instant.now().plusSeconds(SSE_TICKET_TTL_SECONDS)));
        return token;
    }

    public Optional<Integer> consumeTicket(String ticket) {
        if (ticket == null || ticket.isBlank()) {
            return Optional.empty();
        }
        SseTicket entry = sseTickets.remove(ticket.trim());
        if (entry == null || entry.expiresAt().isBefore(Instant.now())) {
            return Optional.empty();
        }
        return Optional.of(entry.userId());
    }

    private void purgeExpiredTickets() {
        Instant now = Instant.now();
        sseTickets.entrySet().removeIf(e -> e.getValue().expiresAt().isBefore(now));
    }

    public boolean hasActiveSubscribers(Integer userId) {
        if (userId == null) {
            return false;
        }
        Map<String, SseEmitter> emitters = subscribersByUser.get(userId);
        return emitters != null && !emitters.isEmpty();
    }

    public SseEmitter subscribe(Integer userId, String remoteIp, long initialUnreadCount) {
        String safeIp = (remoteIp != null && !remoteIp.isBlank()) ? remoteIp.trim() : "unknown";
        Map<String, SseEmitter> userEmitters = subscribersByUser.computeIfAbsent(userId, ignored -> new ConcurrentHashMap<>());
        if (userEmitters.size() >= MAX_CONNECTIONS_PER_USER) {
            throw new TooManyRequestsException("Too many active notification tabs open for this account", 10L);
        }

        AtomicInteger ipCounter = activeConnectionsByIp.computeIfAbsent(safeIp, ignored -> new AtomicInteger(0));
        if (ipCounter.incrementAndGet() > MAX_CONNECTIONS_PER_IP) {
            ipCounter.decrementAndGet();
            throw new TooManyRequestsException("Too many concurrent notification streams from your network", 10L);
        }

        String clientId = "notif-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        userEmitters.put(clientId, emitter);
        AtomicBoolean cleaned = new AtomicBoolean(false);

        Runnable cleanup = () -> {
            if (!cleaned.compareAndSet(false, true)) {
                return;
            }
            if (ipCounter.decrementAndGet() <= 0) {
                activeConnectionsByIp.remove(safeIp, ipCounter);
            }
            Map<String, SseEmitter> current = subscribersByUser.get(userId);
            if (current != null) {
                current.remove(clientId, emitter);
                if (current.isEmpty()) {
                    subscribersByUser.remove(userId, current);
                }
            }
        };

        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ex -> cleanup.run());

        try {
            emitter.send(SseEmitter.event()
                    .name("CONNECTED")
                    .data(Map.of(
                            "clientId", clientId,
                            "unreadCount", initialUnreadCount
                    ), MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException ex) {
            cleanup.run();
        }

        return emitter;
    }

    public void pushNotification(Integer userId, NotificationResponse notification, long unreadCount) {
        if (userId == null || notification == null) {
            return;
        }
        sendToUser(userId, "NOTIFICATION", Map.of(
                "notification", notification,
                "unreadCount", unreadCount
        ));
    }

    public void pushUnreadCount(Integer userId, long unreadCount) {
        if (userId == null) {
            return;
        }
        sendToUser(userId, "UNREAD_COUNT", Map.of("unreadCount", unreadCount));
    }

    private void sendToUser(Integer userId, String eventName, Object payload) {
        Map<String, SseEmitter> userEmitters = subscribersByUser.get(userId);
        if (userEmitters == null || userEmitters.isEmpty()) {
            return;
        }
        for (Map.Entry<String, SseEmitter> entry : userEmitters.entrySet()) {
            SseEmitter emitter = entry.getValue();
            try {
                emitter.send(SseEmitter.event()
                        .name(eventName)
                        .data(payload, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException ex) {
                userEmitters.remove(entry.getKey(), emitter);
                try {
                    emitter.complete();
                } catch (Exception ignored) {
                }
            }
        }
        if (userEmitters.isEmpty()) {
            subscribersByUser.remove(userId, userEmitters);
        }
    }
}
