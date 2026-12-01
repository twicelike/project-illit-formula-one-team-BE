package project.illit.smedia.livestream.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateLivestreamStatusRequest(
        @NotBlank(message = "Target status is required")
        String status,
        String playbackUrl,
        String coverImageUrl,
        Integer durationSeconds
) {
}
