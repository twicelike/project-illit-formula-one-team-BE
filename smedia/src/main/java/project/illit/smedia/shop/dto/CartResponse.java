package project.illit.smedia.shop.dto;

import java.time.LocalDateTime;
import java.util.List;

public record CartResponse(
        Integer userId,
        List<CartItemResponse> items,
        int totalQuantity,
        int subtotal,
        int estimatedShippingFee,
        int freeShippingThresholdCents,
        LocalDateTime updatedAt
) {
}
