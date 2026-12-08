package project.illit.smedia.shop.dto;

import jakarta.validation.constraints.Size;

public record PayOrderRequest(
        @Size(max = 30, message = "paymentMethod must not exceed 30 characters")
        String paymentMethod
) {
}
