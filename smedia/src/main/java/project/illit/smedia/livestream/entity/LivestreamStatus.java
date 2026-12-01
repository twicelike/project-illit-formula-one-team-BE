package project.illit.smedia.livestream.entity;

import project.illit.smedia.common.exception.BadRequestException;

import java.util.Locale;

public enum LivestreamStatus {
    SCHEDULED,
    LIVE,
    ENDED;

    public static LivestreamStatus parseOrDefault(String raw, LivestreamStatus fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if ("REPLAY".equals(normalized) || "VOD".equals(normalized)) {
            return ENDED;
        }
        if ("ON_AIR".equals(normalized) || "ONAIR".equals(normalized)) {
            return LIVE;
        }
        if ("UPCOMING".equals(normalized)) {
            return SCHEDULED;
        }
        try {
            return LivestreamStatus.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid livestream status: " + raw + ". Allowed values: SCHEDULED, LIVE, ENDED");
        }
    }
}
