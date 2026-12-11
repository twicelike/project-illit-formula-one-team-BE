package project.illit.smedia.livestream.dto;

public record LivestreamHeartResponse(
        Integer livestreamId,
        int addedHearts,
        int totalHearts,
        int activeViewers,
        int peakViewers,
        int totalViews
) {
}
