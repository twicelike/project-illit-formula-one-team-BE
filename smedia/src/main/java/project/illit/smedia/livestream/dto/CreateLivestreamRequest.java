package project.illit.smedia.livestream.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record CreateLivestreamRequest(
        Integer fandomId,
        Integer artistId,
        @NotBlank(message = "Livestream title is required")
        @Size(max = 255, message = "Title must not exceed 255 characters")
        String title,
        @Size(max = 4000, message = "Description must not exceed 4000 characters")
        String description,
        String coverImageUrl,
        String provider,
        String providerChannelId,
        String playbackUrl,
        String status,
        LocalDateTime scheduledAt,
        @Size(max = 500, message = "Initial pinned message must not exceed 500 characters")
        String initialPinnedMessage
) {
}
