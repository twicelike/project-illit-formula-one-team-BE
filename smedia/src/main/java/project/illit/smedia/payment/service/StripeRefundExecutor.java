package project.illit.smedia.payment.service;

/**
 * Decouples shop order cancellation refunds from the payment module to avoid circular bean dependencies.
 */
public interface StripeRefundExecutor {

    boolean refundPaymentIntent(String paymentIntentId, String idempotencyKey, String reason);
}
