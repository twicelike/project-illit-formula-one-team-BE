package project.illit.smedia.event.entity;

import project.illit.smedia.common.exception.BadRequestException;

public enum EventApplicationStatus {
    PENDING,
    APPROVED,
    REJECTED;

    public static EventApplicationStatus parseRequired(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Application status is required");
        }
        try {
            return EventApplicationStatus.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Unsupported application status: " + raw);
        }
    }
}
