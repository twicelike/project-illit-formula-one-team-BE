package project.illit.smedia.shop.dto;

import jakarta.validation.constraints.Size;

public record CancelOrderRequest(
        @Size(max = 500, message = "reason must not exceed 500 characters")
        String reason
) {
}
