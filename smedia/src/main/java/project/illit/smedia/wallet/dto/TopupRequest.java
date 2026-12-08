package project.illit.smedia.wallet.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TopupRequest(
        @NotBlank(message = "packId is required")
        @Size(max = 50, message = "packId must not exceed 50 characters")
        String packId,

        @Size(max = 50, message = "gatewayName must not exceed 50 characters")
        String gatewayName,

        @Size(max = 120, message = "idempotencyKey must not exceed 120 characters")
        String idempotencyKey
) {
}
