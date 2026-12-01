package project.illit.smedia.livestream.dto;

import jakarta.validation.constraints.Size;
import project.illit.smedia.common.validation.SafeMediaUrl;

import java.time.LocalDateTime;

public record UpdateLivestreamRequest(
        @Size(max = 255, message = "Title must not exceed 255 characters")
        String title,
        @Size(max = 2000, message = "Description must not exceed 2000 characters")
        String description,
        @Size(max = 500, message = "Cover image URL must not exceed 500 characters")
        @SafeMediaUrl
        String coverImageUrl,
        @Size(max = 500, message = "Playback URL must not exceed 500 characters")
        @SafeMediaUrl
        String playbackUrl,
        String provider,
        LocalDateTime scheduledAt,
        String visibility,
        Boolean chatEnabled,
        Boolean isFeatured
) {
}
