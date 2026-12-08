package project.illit.smedia.shop.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateOrderRequest(
        @Size(max = 100, message = "idempotencyKey must not exceed 100 characters")
        String idempotencyKey,

        @Size(max = 30, message = "paymentMethod must not exceed 30 characters")
        String paymentMethod,

        @Size(max = 100, message = "voucherCode must not exceed 100 characters")
        String voucherCode,

        @NotBlank(message = "recipientName is required")
        @Size(max = 120, message = "recipientName must not exceed 120 characters")
        String recipientName,

        @NotBlank(message = "recipientPhone is required")
        @Size(max = 30, message = "recipientPhone must not exceed 30 characters")
        String recipientPhone,

        @NotBlank(message = "shippingAddress is required")
        @Size(max = 1000, message = "shippingAddress must not exceed 1000 characters")
        String shippingAddress,

        @Size(max = 1000, message = "note must not exceed 1000 characters")
        String note,

        @Size(max = 50, message = "Cannot order more than 50 distinct items at once")
        List<@Valid AddCartItemRequest> items
) {
}
