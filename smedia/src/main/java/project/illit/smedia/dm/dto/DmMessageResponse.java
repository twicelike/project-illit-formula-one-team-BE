package project.illit.smedia.dm.dto;

import java.time.LocalDateTime;

public record DmMessageResponse(
        Long id,
        Long roomId,
        Integer senderId,
        String senderName,
        String senderAvatar,
        String senderRole,
        boolean senderVerified,
        Integer recipientUserId,
        boolean isBroadcast,
        String messageType,
        String content,
        String mediaUrl,
        boolean artistLiked,
        LocalDateTime createdAt,
        boolean mine
) {
}
