package project.illit.smedia.shop.entity;

import project.illit.smedia.common.exception.BadRequestException;

import java.util.Locale;

public enum OrderStatus {
    PENDING_PAYMENT,
    PAID,
    CONFIRMED,
    PACKING,
    SHIPPING,
    DELIVERED,
    COMPLETED,
    CANCELLED,
    REFUNDED;

    public static OrderStatus fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Order status is required");
        }
        try {
            return OrderStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Unsupported order status: " + raw);
        }
    }
}
