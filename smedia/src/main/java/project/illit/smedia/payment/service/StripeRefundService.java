package project.illit.smedia.payment.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.payment.config.StripeProperties;
import project.illit.smedia.payment.entity.PaymentAttemptStatus;
import project.illit.smedia.payment.repository.PaymentAttemptRepository;

@Slf4j
@Service
@RequiredArgsConstructor
public class StripeRefundService implements StripeRefundExecutor {

    private final StripeProperties stripeProperties;
    private final StripeApiClient stripeApiClient;
    private final PaymentAttemptRepository paymentAttemptRepository;

    @Override
    @Transactional
    public boolean refundPaymentIntent(String paymentIntentId, String idempotencyKey, String reason) {
        if (paymentIntentId == null || paymentIntentId.isBlank()) {
            return false;
        }
        if (!stripeProperties.isSecretKeyConfigured()) {
            log.warn("Stripe secret key is missing; skipping external Stripe refund call for {}", paymentIntentId);
            return false;
        }
        stripeApiClient.createRefund(paymentIntentId, idempotencyKey, reason);
        paymentAttemptRepository.findByPaymentIntentId(paymentIntentId).ifPresent(attempt -> {
            attempt.setStatus(PaymentAttemptStatus.REFUNDED.name());
            attempt.setFailureReason(reason);
            paymentAttemptRepository.save(attempt);
        });
        return true;
    }
}
