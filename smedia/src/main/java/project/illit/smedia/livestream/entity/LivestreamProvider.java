package project.illit.smedia.livestream.entity;

import java.util.Locale;

public enum LivestreamProvider {
    WEBCAM,
    MP4,
    YOUTUBE,
    HLS;

    public static LivestreamProvider parseOrDefault(String raw) {
        if (raw == null || raw.isBlank()) {
            return MP4;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if ("CAMERA".equals(normalized) || "WEBRTC".equals(normalized) || "SCREEN".equals(normalized)) {
            return WEBCAM;
        }
        if ("VIDEO".equals(normalized) || "FILE".equals(normalized)) {
            return MP4;
        }
        try {
            return LivestreamProvider.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            return MP4;
        }
    }
}
