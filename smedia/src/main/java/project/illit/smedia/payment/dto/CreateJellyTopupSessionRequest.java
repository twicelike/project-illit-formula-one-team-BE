package project.illit.smedia.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateJellyTopupSessionRequest(
        @NotBlank(message = "packId is required")
        @Size(max = 60, message = "packId must not exceed 60 characters")
        String packId,

        @Size(max = 120, message = "idempotencyKey must not exceed 120 characters")
        String idempotencyKey
) {
}
