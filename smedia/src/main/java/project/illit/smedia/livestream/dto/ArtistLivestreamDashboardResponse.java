package project.illit.smedia.livestream.dto;

import project.illit.smedia.common.dto.PageResponse;

public record ArtistLivestreamDashboardResponse(
        long totalBroadcasts,
        long liveCount,
        long scheduledCount,
        long replayCount,
        long hiddenCount,
        long totalViews,
        long totalHearts,
        long totalMessages,
        PageResponse<LivestreamResponse> items
) {
}
