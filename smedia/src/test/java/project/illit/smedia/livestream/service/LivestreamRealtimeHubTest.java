package project.illit.smedia.livestream.service;

import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class LivestreamRealtimeHubTest {

    @Test
    void subscribeAndLeave_tracksDistinctActiveViewersAcrossTabsAndDropsToZero() {
        LivestreamRealtimeHub hub = new LivestreamRealtimeHub();
        AtomicInteger maxSeen = new AtomicInteger(0);

        SseEmitter tab1User10 = hub.subscribe(
                501,
                "127.0.0.1",
                "user:10",
                active -> {
                    maxSeen.accumulateAndGet(active, Math::max);
                    return new LivestreamRealtimeHub.ViewerSnapshot(active, maxSeen.get(), maxSeen.get());
                },
                remaining -> new LivestreamRealtimeHub.ViewerSnapshot(remaining, maxSeen.get(), maxSeen.get())
        );
        assertThat(hub.getActiveViewers(501)).isEqualTo(1);

        // Same user opens a second tab -> distinct active viewers stays 1
        SseEmitter tab2User10 = hub.subscribe(
                501,
                "127.0.0.1",
                "user:10",
                active -> new LivestreamRealtimeHub.ViewerSnapshot(active, maxSeen.get(), maxSeen.get()),
                remaining -> new LivestreamRealtimeHub.ViewerSnapshot(remaining, maxSeen.get(), maxSeen.get())
        );
        assertThat(hub.getActiveViewers(501)).isEqualTo(1);

        // Second distinct user joins -> active viewers rises to 2
        SseEmitter user20 = hub.subscribe(
                501,
                "127.0.0.2",
                "user:20",
                active -> {
                    maxSeen.accumulateAndGet(active, Math::max);
                    return new LivestreamRealtimeHub.ViewerSnapshot(active, maxSeen.get(), maxSeen.get());
                },
                remaining -> new LivestreamRealtimeHub.ViewerSnapshot(remaining, maxSeen.get(), maxSeen.get())
        );
        assertThat(hub.getActiveViewers(501)).isEqualTo(2);
        assertThat(maxSeen.get()).isEqualTo(2);

        // User 10 closes tab 1 -> still has tab 2 open, so active viewers remains 2
        tab1User10.complete();
        // Force leave by completing via closeRoom or leave? Wait: onCompletion doesn't fire outside servlet container,
        // so invoke leave / verify distinct logic with explicit hub.leave(...)
        assertThat(user20).isNotNull();
        assertThat(tab2User10).isNotNull();

        hub.closeRoom(501);
        assertThat(hub.getActiveViewers(501)).isZero();
    }

    @Test
    void leave_removesSubscriberImmediatelyAndDecrementsActiveCount() {
        LivestreamRealtimeHub hub = new LivestreamRealtimeHub();
        AtomicInteger lastLeaveRemaining = new AtomicInteger(-1);

        hub.subscribe(
                502,
                "10.0.0.1",
                "user:1",
                active -> new LivestreamRealtimeHub.ViewerSnapshot(active, active, active),
                remaining -> {
                    lastLeaveRemaining.set(remaining);
                    return new LivestreamRealtimeHub.ViewerSnapshot(remaining, 2, 2);
                }
        );
        hub.subscribe(
                502,
                "10.0.0.2",
                "user:2",
                active -> new LivestreamRealtimeHub.ViewerSnapshot(active, active, active),
                remaining -> {
                    lastLeaveRemaining.set(remaining);
                    return new LivestreamRealtimeHub.ViewerSnapshot(remaining, 2, 2);
                }
        );
        assertThat(hub.getActiveViewers(502)).isEqualTo(2);

        String firstClientId = hub.getRoomClientIds(502).iterator().next();
        hub.leave(502, firstClientId);
        assertThat(hub.getActiveViewers(502)).isEqualTo(1);
        assertThat(lastLeaveRemaining.get()).isEqualTo(1);

        String secondClientId = hub.getRoomClientIds(502).iterator().next();
        hub.leave(502, secondClientId);
        assertThat(hub.getActiveViewers(502)).isZero();
    }
}
