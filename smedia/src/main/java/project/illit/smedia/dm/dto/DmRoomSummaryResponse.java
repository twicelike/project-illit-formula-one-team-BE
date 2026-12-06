package project.illit.smedia.dm.dto;

import java.time.LocalDateTime;

public record DmRoomSummaryResponse(
        Long roomId,
        String type,
        Integer fandomId,
        String fandomName,
        Integer partnerUserId,
        String partnerName,
        String partnerAvatar,
        String partnerRole,
        boolean partnerVerified,
        String statusText,
        boolean allowFanReplies,
        boolean muted,
        String communityNickname,
        String lastMessagePreview,
        LocalDateTime lastMessageAt,
        long unreadCount,
        int remainingFanMessages
) {
}
