package project.illit.smedia.dm.dto;

import java.time.LocalDateTime;

public record DmArtistFanThreadResponse(
        Integer fanUserId,
        String fanNickname,
        String fanAvatar,
        boolean blocked,
        long messageCount,
        String lastMessagePreview,
        LocalDateTime lastMessageAt,
        boolean lastMessageFromFan
) {
}
