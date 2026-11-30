package project.illit.smedia.event.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateEventApplicationStatusRequest(
        @NotBlank(message = "Status is required")
        String status
) {
}
