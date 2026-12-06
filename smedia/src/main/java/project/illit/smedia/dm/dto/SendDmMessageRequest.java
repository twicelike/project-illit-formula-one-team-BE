package project.illit.smedia.dm.dto;

import jakarta.validation.constraints.Size;
import project.illit.smedia.common.validation.SafeMediaUrl;

public record SendDmMessageRequest(
        @Size(max = 1000, message = "Message content must not exceed 1000 characters")
        String content,

        @SafeMediaUrl
        String mediaUrl
) {
}
