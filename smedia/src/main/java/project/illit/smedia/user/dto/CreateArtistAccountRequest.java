package project.illit.smedia.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import project.illit.smedia.common.validation.SafeMediaUrl;

import java.time.LocalDateTime;

public record CreateArtistAccountRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Email format is invalid")
        @Size(max = 255)
        String email,

        @NotBlank(message = "Legal/account name is required")
        @Size(min = 2, max = 255)
        String name,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 100, message = "Password must be between 8 and 100 characters")
        String password,

        @NotBlank(message = "Stage name is required")
        @Size(max = 255)
        String stageName,

        String bio,

        @Size(max = 255)
        @SafeMediaUrl
        String avatar,

        @NotNull(message = "Company id is required")
        Integer companyId,

        LocalDateTime debutDate
) {
}
