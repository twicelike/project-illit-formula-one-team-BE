package project.illit.smedia.payment.dto;

public record PaymentConfigResponse(
        boolean stripeEnabled,
        String currency
) {
}
