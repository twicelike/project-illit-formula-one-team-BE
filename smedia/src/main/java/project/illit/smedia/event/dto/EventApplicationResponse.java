package project.illit.smedia.event.dto;

import project.illit.smedia.event.entity.Event;
import project.illit.smedia.event.entity.EventApplication;
import project.illit.smedia.user.entity.User;

import java.time.LocalDateTime;

public record EventApplicationResponse(
        Integer id,
        Integer eventId,
        Integer fandomId,
        String fandomName,
        String eventTitle,
        String eventType,
        LocalDateTime eventStartTime,
        LocalDateTime eventEndTime,
        Integer userId,
        String userName,
        String userEmail,
        String userAvatar,
        String ticketCode,
        String status,
        LocalDateTime createdAt
) {
    public static EventApplicationResponse from(EventApplication app) {
        if (app == null) {
            return null;
        }
        Event ev = app.getEvent();
        User u = app.getUser();
        var f = ev != null ? ev.getFandom() : null;
        return new EventApplicationResponse(
                app.getId(),
                ev != null ? ev.getId() : null,
                f != null ? f.getId() : null,
                f != null ? f.getName() : null,
                ev != null ? ev.getTitle() : null,
                ev != null ? ev.getType() : null,
                ev != null ? ev.getEventStartTime() : null,
                ev != null ? ev.getEventEndTime() : null,
                u != null ? u.getId() : null,
                u != null ? u.getName() : null,
                u != null ? u.getEmail() : null,
                u != null ? u.getAvatar() : null,
                app.getTicketCode(),
                app.getStatus(),
                app.getCreatedAt()
        );
    }
}
