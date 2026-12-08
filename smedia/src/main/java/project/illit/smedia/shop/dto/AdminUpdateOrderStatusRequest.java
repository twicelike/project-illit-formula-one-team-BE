package project.illit.smedia.shop.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminUpdateOrderStatusRequest(
        @NotBlank(message = "status is required")
        String status,

        @Size(max = 100, message = "trackingNumber must not exceed 100 characters")
        String trackingNumber,

        @Size(max = 500, message = "cancelReason must not exceed 500 characters")
        String cancelReason
) {
}
