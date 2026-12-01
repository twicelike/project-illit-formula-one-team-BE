package project.illit.smedia.livestream.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateLiveMessageRequest(
        @NotBlank(message = "Message content must not be empty")
        @Size(max = 500, message = "Message content must not exceed 500 characters")
        String content,
        Boolean pin
) {
}
