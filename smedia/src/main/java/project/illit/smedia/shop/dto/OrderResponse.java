package project.illit.smedia.shop.dto;

import project.illit.smedia.shop.entity.ShopOrder;

import java.time.LocalDateTime;
import java.util.List;

public record OrderResponse(
        Long id,
        String orderCode,
        Integer userId,
        String status,
        String paymentMethod,
        String paymentStatus,
        Integer subtotal,
        Integer discountAmount,
        Integer shippingFee,
        Integer totalAmount,
        Integer jellyAmount,
        String voucherCode,
        String recipientName,
        String recipientPhone,
        String shippingAddress,
        String trackingNumber,
        String note,
        String cancelReason,
        LocalDateTime expiresAt,
        LocalDateTime paidAt,
        LocalDateTime shippedAt,
        LocalDateTime deliveredAt,
        LocalDateTime completedAt,
        LocalDateTime cancelledAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<OrderItemResponse> items
) {
    public static OrderResponse from(ShopOrder order, List<OrderItemResponse> items) {
        return new OrderResponse(
                order.getId(),
                order.getOrderCode(),
                order.getUser() != null ? order.getUser().getId() : null,
                order.getStatus(),
                order.getPaymentMethod(),
                order.getPaymentStatus(),
                order.getSubtotal(),
                order.getDiscountAmount(),
                order.getShippingFee(),
                order.getTotalAmount(),
                order.getJellyAmount(),
                order.getVoucherCode(),
                order.getRecipientName(),
                order.getRecipientPhone(),
                order.getShippingAddress(),
                order.getTrackingNumber(),
                order.getNote(),
                order.getCancelReason(),
                order.getExpiresAt(),
                order.getPaidAt(),
                order.getShippedAt(),
                order.getDeliveredAt(),
                order.getCompletedAt(),
                order.getCancelledAt(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                items != null ? items : List.of()
        );
    }
}
