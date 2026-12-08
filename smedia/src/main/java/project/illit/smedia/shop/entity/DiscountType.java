package project.illit.smedia.shop.entity;

import project.illit.smedia.common.exception.BadRequestException;

import java.util.Locale;

public enum DiscountType {
    PERCENT,
    FIXED;

    public static DiscountType fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Discount type is required");
        }
        try {
            return DiscountType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Unsupported voucher discountType: " + raw);
        }
    }
}
