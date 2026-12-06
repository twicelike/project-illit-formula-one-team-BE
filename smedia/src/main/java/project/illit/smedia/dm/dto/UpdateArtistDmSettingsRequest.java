package project.illit.smedia.dm.dto;

import jakarta.validation.constraints.Size;

public record UpdateArtistDmSettingsRequest(
        @Size(max = 160, message = "Status message must not exceed 160 characters")
        String statusText,
        Boolean allowFanReplies
) {
}
