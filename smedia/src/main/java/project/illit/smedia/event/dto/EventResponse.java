package project.illit.smedia.event.dto;

import project.illit.smedia.event.entity.Event;
import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.user.entity.User;

import java.time.LocalDateTime;

public record EventResponse(
        Integer id,
        Integer fandomId,
        String fandomName,
        Integer adminId,
        String adminName,
        String type,
        String title,
        String description,
        LocalDateTime applyStartTime,
        LocalDateTime applyEndTime,
        LocalDateTime eventStartTime,
        LocalDateTime eventEndTime,
        Integer capacity,
        long registeredCount,
        Integer remainingCapacity,
        boolean applicationOpen,
        EventApplicationResponse myApplication,
        LocalDateTime createdAt
) {
    public static EventResponse of(
            Event event,
            long registeredCount,
            EventApplicationResponse myApplication
    ) {
        User adm = event.getAdmin();
        OfficialFandom f = event.getFandom();
        Integer cap = event.getCapacity();
        Integer remaining = (cap != null && cap > 0)
                ? (int) Math.max(0L, cap - registeredCount)
                : null;

        LocalDateTime now = LocalDateTime.now();
        boolean afterStart = event.getApplyStartTime() == null || !now.isBefore(event.getApplyStartTime());
        boolean beforeEnd = event.getApplyEndTime() == null || !now.isAfter(event.getApplyEndTime());
        boolean hasSpot = remaining == null || remaining > 0;
        boolean open = afterStart && beforeEnd && hasSpot;

        return new EventResponse(
                event.getId(),
                f != null ? f.getId() : null,
                f != null ? f.getName() : null,
                adm != null ? adm.getId() : null,
                adm != null ? adm.getName() : "Weverse Official",
                event.getType(),
                event.getTitle(),
                event.getDescription(),
                event.getApplyStartTime(),
                event.getApplyEndTime(),
                event.getEventStartTime(),
                event.getEventEndTime(),
                cap,
                registeredCount,
                remaining,
                open,
                myApplication,
                event.getCreatedAt()
        );
    }
}
