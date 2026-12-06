package project.illit.smedia.fandom.dto;

import jakarta.validation.constraints.Size;

public record JoinFandomRequest(
        @Size(max = 30, message = "Community nickname must not exceed 30 characters")
        String nickname
) {
}
