package project.illit.smedia.payment.dto;

public record StripeVerifySessionResponse(
        String sessionId,
        String attemptStatus,
        String stripePaymentStatus,
        String referenceType,
        Long referenceId,
        String packId,
        boolean completed
) {
}
