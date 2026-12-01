package project.illit.smedia.livestream.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record WebRtcSignalRequest(
        @NotBlank(message = "Signal type is required")
        @Size(max = 32, message = "Signal type must not exceed 32 characters")
        String type,
        @NotBlank(message = "Sender client ID is required")
        @Size(max = 80, message = "Sender client ID must not exceed 80 characters")
        String senderId,
        @Size(max = 80, message = "Target client ID must not exceed 80 characters")
        String targetId,
        Map<String, Object> payload
) {
}
