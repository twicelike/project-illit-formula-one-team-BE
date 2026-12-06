package project.illit.smedia.livestream.dto;

import project.illit.smedia.livestream.entity.LivestreamMessage;
import project.illit.smedia.user.entity.User;

import java.time.LocalDateTime;

public record LivestreamMessageResponse(
        Integer id,
        Integer livestreamId,
        Integer userId,
        String authorName,
        String authorAvatar,
        String authorRole,
        boolean artistMessage,
        boolean pinned,
        String content,
        LocalDateTime createdAt
) {
    public static LivestreamMessageResponse from(LivestreamMessage msg) {
        return from(msg, null);
    }

    public static LivestreamMessageResponse from(LivestreamMessage msg, String communityNickname) {
        User u = msg.getUser();
        String roleName = (u != null && u.getRole() != null) ? u.getRole().getName() : "FAN";
        boolean isArt = Boolean.TRUE.equals(msg.getIsArtist()) || "ARTIST".equalsIgnoreCase(roleName);
        String displayName = (!isArt && communityNickname != null && !communityNickname.isBlank())
                ? communityNickname
                : (u != null ? u.getName() : "Weverse Fan");
        return new LivestreamMessageResponse(
                msg.getId(),
                msg.getLivestream() != null ? msg.getLivestream().getId() : null,
                u != null ? u.getId() : null,
                displayName,
                u != null ? u.getAvatar() : null,
                roleName,
                isArt,
                Boolean.TRUE.equals(msg.getIsPinned()),
                msg.getContent(),
                msg.getCreatedAt()
        );
    }
}
