package project.illit.smedia.fandom.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateCommunityNicknameRequest(
        @NotBlank(message = "Community nickname is required")
        @Size(min = 2, max = 30, message = "Community nickname must be between 2 and 30 characters")
        String nickname
) {
}
