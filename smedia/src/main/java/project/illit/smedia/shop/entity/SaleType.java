package project.illit.smedia.shop.entity;

import project.illit.smedia.common.exception.BadRequestException;

import java.util.Locale;

public enum SaleType {
    STANDARD,
    PRE_ORDER,
    LIMITED,
    MEMBERSHIP_ONLY;

    public static SaleType fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return STANDARD;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        try {
            return SaleType.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Unsupported product saleType: " + raw);
        }
    }
}
