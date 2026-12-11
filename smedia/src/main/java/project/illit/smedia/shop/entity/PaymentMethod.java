package project.illit.smedia.shop.entity;

import project.illit.smedia.common.exception.BadRequestException;

import java.util.Locale;

public enum PaymentMethod {
    WALLET_JELLY,
    STRIPE,
    SANDBOX_CARD,
    COD;

    public static PaymentMethod fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return WALLET_JELLY;
        }
        try {
            return PaymentMethod.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Unsupported payment method: " + raw);
        }
    }
}
