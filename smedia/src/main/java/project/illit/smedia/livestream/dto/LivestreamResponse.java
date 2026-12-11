package project.illit.smedia.livestream.dto;

import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.livestream.entity.Livestream;
import project.illit.smedia.user.entity.ArtistProfile;

import java.time.Duration;
import java.time.LocalDateTime;

public record LivestreamResponse(
        Integer id,
        Integer fandomId,
        String fandomName,
        Integer artistId,
        String artistStageName,
        String artistAvatar,
        String companyName,
        String title,
        String description,
        String coverImageUrl,
        String provider,
        String providerChannelId,
        String playbackUrl,
        String status,
        LocalDateTime scheduledAt,
        LocalDateTime startedAt,
        LocalDateTime endedAt,
        LocalDateTime createdAt,
        int durationSeconds,
        String durationLabel,
        long serverElapsedSeconds,
        int activeViewers,
        int peakViewers,
        int totalViews,
        int totalHearts,
        long totalMessages,
        LivestreamMessageResponse pinnedMessage,
        String visibility,
        boolean chatEnabled,
        boolean isFeatured,
        LocalDateTime updatedAt
) {
    public static LivestreamResponse of(
            Livestream live,
            int activeViewers,
            long totalMessages,
            LivestreamMessageResponse pinnedMessage
    ) {
        OfficialFandom fandom = live.getFandom();
        ArtistProfile artist = live.getArtist();

        int durSec = live.getDurationSeconds() != null ? live.getDurationSeconds() : 0;
        long elapsed = 0L;
        LocalDateTime now = LocalDateTime.now();

        if ("LIVE".equalsIgnoreCase(live.getStatus())) {
            LocalDateTime start = live.getStartedAt() != null ? live.getStartedAt() : live.getCreatedAt();
            if (start != null && now.isAfter(start)) {
                elapsed = Math.max(0L, Duration.between(start, now).getSeconds());
            }
        } else if ("ENDED".equalsIgnoreCase(live.getStatus()) && durSec <= 0) {
            if (live.getStartedAt() != null && live.getEndedAt() != null && live.getEndedAt().isAfter(live.getStartedAt())) {
                durSec = (int) Math.max(60L, Duration.between(live.getStartedAt(), live.getEndedAt()).getSeconds());
            } else {
                durSec = 1458; // default 24:18 for replays without explicit duration
            }
        }

        String durLabel = switch (live.getStatus() != null ? live.getStatus().toUpperCase() : "SCHEDULED") {
            case "LIVE" -> formatClock(elapsed);
            case "SCHEDULED" -> "UPCOMING";
            default -> formatClock(durSec > 0 ? durSec : 1458);
        };

        int effectiveActive = ("LIVE".equalsIgnoreCase(live.getStatus()) || "SCHEDULED".equalsIgnoreCase(live.getStatus()))
                ? Math.max(0, activeViewers)
                : 0;
        int peak = Math.max(live.getPeakViewers() != null ? live.getPeakViewers() : 0, effectiveActive);
        int totalViews = Math.max(live.getTotalViews() != null ? live.getTotalViews() : 0, peak);

        String fallbackCover = live.getCoverImageUrl();
        if ((fallbackCover == null || fallbackCover.isBlank()) && artist != null && artist.getAvatar() != null) {
            fallbackCover = artist.getAvatar();
        }
        if ((fallbackCover == null || fallbackCover.isBlank()) && fandom != null && fandom.getBannerUrl() != null) {
            fallbackCover = fandom.getBannerUrl();
        }

        String resolvedVisibility = (live.getVisibility() != null && !live.getVisibility().isBlank())
                ? live.getVisibility().toUpperCase()
                : "PUBLIC";
        boolean resolvedChatEnabled = !Boolean.FALSE.equals(live.getChatEnabled());
        boolean resolvedFeatured = Boolean.TRUE.equals(live.getIsFeatured());
        LocalDateTime resolvedUpdatedAt = live.getUpdatedAt() != null ? live.getUpdatedAt() : live.getCreatedAt();

        return new LivestreamResponse(
                live.getId(),
                fandom != null ? fandom.getId() : null,
                fandom != null ? fandom.getName() : null,
                artist != null ? artist.getUserId() : null,
                artist != null ? artist.getStageName() : "Official Artist",
                artist != null && artist.getAvatar() != null ? artist.getAvatar() : fallbackCover,
                (artist != null && artist.getCompany() != null) ? artist.getCompany().getName() : null,
                live.getTitle(),
                live.getDescription(),
                fallbackCover,
                live.getProvider(),
                live.getProviderChannelId(),
                live.getPlaybackUrl(),
                live.getStatus(),
                live.getScheduledAt(),
                live.getStartedAt(),
                live.getEndedAt(),
                live.getCreatedAt(),
                durSec,
                durLabel,
                elapsed,
                effectiveActive,
                peak,
                totalViews,
                live.getTotalHearts() != null ? live.getTotalHearts() : 0,
                totalMessages,
                pinnedMessage,
                resolvedVisibility,
                resolvedChatEnabled,
                resolvedFeatured,
                resolvedUpdatedAt
        );
    }

    private static String formatClock(long totalSeconds) {
        long safe = Math.max(0L, totalSeconds);
        long hours = safe / 3600;
        long mins = (safe % 3600) / 60;
        long secs = safe % 60;
        if (hours > 0) {
            return String.format("%02d:%02d:%02d", hours, mins, secs);
        }
        return String.format("%02d:%02d", mins, secs);
    }
}
