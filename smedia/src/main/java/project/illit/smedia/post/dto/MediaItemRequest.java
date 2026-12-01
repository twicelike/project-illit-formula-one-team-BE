package project.illit.smedia.post.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import project.illit.smedia.common.validation.SafeMediaUrl;

public record MediaItemRequest(
        @NotBlank(message = "Media URL is required")
        @Size(max = 255, message = "Media URL must not exceed 255 characters")
        @SafeMediaUrl
        String mediaUrl,

        @Size(max = 255, message = "Thumbnail URL must not exceed 255 characters")
        @SafeMediaUrl
        String thumbnail
) {
}
