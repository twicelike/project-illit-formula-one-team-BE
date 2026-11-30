package project.illit.smedia.event.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public record EventRequest(
        Integer fandomId,
        String type,
        @NotBlank(message = "Event title is required")
        @Size(max = 255, message = "Title must not exceed 255 characters")
        String title,
        String description,
        LocalDateTime applyStartTime,
        LocalDateTime applyEndTime,
        LocalDateTime eventStartTime,
        LocalDateTime eventEndTime,
        Integer capacity
) {
}
