package project.illit.smedia.event.entity;

import project.illit.smedia.common.exception.BadRequestException;

public enum EventType {
    NOTICE,
    FANSIGN,
    CONCERT,
    GIVEAWAY;

    public static EventType parseOrDefault(String raw) {
        if (raw == null || raw.isBlank()) {
            return NOTICE;
        }
        try {
            return EventType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Unsupported event type: " + raw);
        }
    }
}
