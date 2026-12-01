package project.illit.smedia.livestream.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record WebRtcSignalRequest(
        @NotBlank(message = "Signal type is required")
        String type,
        @NotBlank(message = "Sender client ID is required")
        String senderId,
        String targetId,
        Map<String, Object> payload
) {
}
