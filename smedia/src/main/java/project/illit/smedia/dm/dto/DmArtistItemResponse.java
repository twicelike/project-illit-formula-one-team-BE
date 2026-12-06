package project.illit.smedia.dm.dto;

public record DmArtistItemResponse(
        Integer artistUserId,
        String stageName,
        String avatar,
        boolean verified,
        Integer fandomId,
        String fandomName,
        String statusText,
        boolean allowFanReplies,
        boolean subscribed,
        boolean muted,
        boolean blocked,
        boolean joinedFandom,
        String communityNickname,
        Long roomId,
        long unreadCount,
        long subscriberCount
) {
}
