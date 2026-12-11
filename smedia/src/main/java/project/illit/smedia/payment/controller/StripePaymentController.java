package project.illit.smedia.payment.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import project.illit.smedia.common.dto.ApiResponse;
import project.illit.smedia.common.ratelimit.RateLimit;
import project.illit.smedia.common.security.CustomUserDetails;
import project.illit.smedia.payment.dto.CreateJellyTopupSessionRequest;
import project.illit.smedia.payment.dto.PaymentConfigResponse;
import project.illit.smedia.payment.dto.StripeCheckoutSessionResponse;
import project.illit.smedia.payment.dto.StripeVerifySessionResponse;
import project.illit.smedia.payment.service.StripePaymentService;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class StripePaymentController {

    private final StripePaymentService stripePaymentService;

    @RateLimit(limit = 60, windowSeconds = 60, name = "payments-config")
    @GetMapping("/config")
    public ResponseEntity<ApiResponse<PaymentConfigResponse>> getConfig() {
        return ResponseEntity.ok(ApiResponse.ok(stripePaymentService.getPublicConfig()));
    }

    @RateLimit(limit = 10, windowSeconds = 60, name = "stripe-order-session")
    @PostMapping("/stripe/orders/{orderId}/checkout-session")
    public ResponseEntity<ApiResponse<StripeCheckoutSessionResponse>> createOrderCheckoutSession(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable Long orderId,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdempotencyKey
    ) {
        StripeCheckoutSessionResponse res = stripePaymentService.createOrderCheckoutSession(
                principal.getId(),
                orderId,
                headerIdempotencyKey
        );
        return ResponseEntity.ok(ApiResponse.ok("Stripe checkout session created", res));
    }

    @RateLimit(limit = 10, windowSeconds = 60, name = "stripe-wallet-session")
    @PostMapping("/stripe/wallet/topup-session")
    public ResponseEntity<ApiResponse<StripeCheckoutSessionResponse>> createJellyTopupSession(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdempotencyKey,
            @Valid @RequestBody CreateJellyTopupSessionRequest request
    ) {
        StripeCheckoutSessionResponse res = stripePaymentService.createJellyTopupSession(
                principal.getId(),
                request,
                headerIdempotencyKey
        );
        return ResponseEntity.ok(ApiResponse.ok("Stripe wallet top-up session created", res));
    }

    @RateLimit(limit = 20, windowSeconds = 60, name = "stripe-verify-session")
    @PostMapping("/stripe/sessions/{sessionId}/verify")
    public ResponseEntity<ApiResponse<StripeVerifySessionResponse>> verifyCheckoutSession(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable String sessionId
    ) {
        StripeVerifySessionResponse res = stripePaymentService.verifyAndSyncSession(
                principal.getId(),
                sessionId
        );
        return ResponseEntity.ok(ApiResponse.ok(res));
    }

    @RateLimit(limit = 120, windowSeconds = 60, keyType = RateLimit.KeyType.IP, name = "stripe-webhook")
    @PostMapping("/stripe/webhook")
    public ResponseEntity<ApiResponse<Void>> handleWebhook(
            @RequestBody String rawPayload,
            @RequestHeader(value = "Stripe-Signature", required = false) String signatureHeader
    ) {
        stripePaymentService.handleWebhook(rawPayload, signatureHeader);
        return ResponseEntity.ok(ApiResponse.ok("Webhook processed"));
    }
}
