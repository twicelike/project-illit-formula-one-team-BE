package project.illit.smedia.payment.dto;

import java.time.LocalDateTime;

public record StripeCheckoutSessionResponse(
        String sessionId,
        String checkoutUrl,
        String status,
        String referenceType,
        Long referenceId,
        String packId,
        Integer amountCents,
        String currency,
        LocalDateTime expiresAt
) {
}
