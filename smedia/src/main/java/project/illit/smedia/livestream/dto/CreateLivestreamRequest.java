package project.illit.smedia.livestream.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import project.illit.smedia.common.validation.SafeMediaUrl;

import java.time.LocalDateTime;

public record CreateLivestreamRequest(
        Integer fandomId,
        Integer artistId,
        @NotBlank(message = "Livestream title is required")
        @Size(max = 255, message = "Title must not exceed 255 characters")
        String title,
        @Size(max = 4000, message = "Description must not exceed 4000 characters")
        String description,
        @SafeMediaUrl
        String coverImageUrl,
        String provider,
        String providerChannelId,
        @SafeMediaUrl
        String playbackUrl,
        String status,
        LocalDateTime scheduledAt,
        @Size(max = 500, message = "Initial pinned message must not exceed 500 characters")
        String initialPinnedMessage
) {
}
