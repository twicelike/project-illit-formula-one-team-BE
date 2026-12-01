package project.illit.smedia.livestream.dto;

import jakarta.validation.constraints.NotBlank;
import project.illit.smedia.common.validation.SafeMediaUrl;

public record UpdateLivestreamStatusRequest(
        @NotBlank(message = "Target status is required")
        String status,
        @SafeMediaUrl
        String playbackUrl,
        @SafeMediaUrl
        String coverImageUrl,
        Integer durationSeconds
) {
}
