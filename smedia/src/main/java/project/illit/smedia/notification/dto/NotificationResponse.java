package project.illit.smedia.notification.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationResponse {

    private Long id;
    private String type;
    private String title;
    private String message;
    private Integer targetId;
    private String targetType;
    private boolean isRead;
    private LocalDateTime readAt;
    private LocalDateTime createdAt;
    private Integer actorId;
    private String actorName;
    private String actorAvatar;
    private String actorRole;
    private boolean actorVerified;
    private Integer fandomId;
    private String fandomName;
}
