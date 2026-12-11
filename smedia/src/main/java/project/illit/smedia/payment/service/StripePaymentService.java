package project.illit.smedia.payment.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ConflictException;
import project.illit.smedia.common.exception.ForbiddenException;
import project.illit.smedia.common.exception.ResourceNotFoundException;
import project.illit.smedia.payment.config.StripeProperties;
import project.illit.smedia.payment.dto.CreateJellyTopupSessionRequest;
import project.illit.smedia.payment.dto.PaymentConfigResponse;
import project.illit.smedia.payment.dto.StripeCheckoutSessionResponse;
import project.illit.smedia.payment.dto.StripeVerifySessionResponse;
import project.illit.smedia.payment.entity.PaymentAttempt;
import project.illit.smedia.payment.entity.PaymentAttemptStatus;
import project.illit.smedia.payment.entity.PaymentReferenceType;
import project.illit.smedia.payment.repository.PaymentAttemptRepository;
import project.illit.smedia.shop.entity.OrderItem;
import project.illit.smedia.shop.entity.OrderStatus;
import project.illit.smedia.shop.entity.PaymentMethod;
import project.illit.smedia.shop.entity.ShopOrder;
import project.illit.smedia.shop.repository.OrderItemRepository;
import project.illit.smedia.shop.repository.ShopOrderRepository;
import project.illit.smedia.shop.service.OrderService;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.UserRepository;
import project.illit.smedia.wallet.dto.JellyPackResponse;
import project.illit.smedia.wallet.service.WalletService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class StripePaymentService {

    private static final int STRIPE_MIN_AMOUNT_CENTS = 50;

    private final StripeProperties stripeProperties;
    private final StripeApiClient stripeApiClient;
    private final StripeWebhookVerifier webhookVerifier;
    private final PaymentAttemptRepository paymentAttemptRepository;
    private final ShopOrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final UserRepository userRepository;
    private final OrderService orderService;
    private final WalletService walletService;
    private final ObjectMapper objectMapper;

    public PaymentConfigResponse getPublicConfig() {
        return new PaymentConfigResponse(stripeProperties.isSecretKeyConfigured(), "usd");
    }

    @Transactional
    public StripeCheckoutSessionResponse createOrderCheckoutSession(
            Integer userId,
            Long orderId,
            String headerIdempotencyKey
    ) {
        ShopOrder order = orderRepository.findWithUserById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        if (order.getUser() == null || !userId.equals(order.getUser().getId())) {
            throw new ForbiddenException("You do not have permission to pay for this order");
        }
        if (!OrderStatus.PENDING_PAYMENT.name().equalsIgnoreCase(order.getStatus())) {
            throw new BadRequestException("Only orders in PENDING_PAYMENT status can initiate Stripe checkout");
        }

        LocalDateTime now = LocalDateTime.now();
        if (order.getExpiresAt() != null && now.isAfter(order.getExpiresAt())) {
            throw new ConflictException("Order payment window has expired");
        }

        int totalCents = order.getTotalAmount() != null ? order.getTotalAmount() : 0;
        if (totalCents < STRIPE_MIN_AMOUNT_CENTS) {
            throw new BadRequestException("Order total must be at least $0.50 USD to pay via Stripe");
        }

        // Reuse an active PENDING checkout session for this order so double clicks stay smooth
        Optional<PaymentAttempt> existingPending = paymentAttemptRepository
                .findFirstByReferenceTypeAndReferenceIdAndStatusOrderByIdDesc(
                        PaymentReferenceType.SHOP_ORDER.name(),
                        orderId,
                        PaymentAttemptStatus.PENDING.name()
                );
        if (existingPending.isPresent()) {
            PaymentAttempt existing = existingPending.get();
            if (existing.getAmountCents().equals(totalCents)
                    && existing.getCheckoutUrl() != null
                    && (existing.getExpiresAt() == null || existing.getExpiresAt().isAfter(now.plusMinutes(2)))) {
                return toSessionResponse(existing);
            }
        }

        List<OrderItem> items = orderItemRepository.findByOrder_IdOrderByIdAsc(orderId);
        String summary = items.stream()
                .map(i -> i.getProductName() + " x" + i.getQuantity())
                .collect(Collectors.joining(", "));
        if (summary.length() > 350) {
            summary = summary.substring(0, 347) + "...";
        }
        if (summary.isBlank()) {
            summary = "IllitOne Official Merch";
        }

        String frontendBase = stripeProperties.normalizedFrontendBaseUrl();
        String successUrl = frontendBase + "/shop/orders/" + orderId + "?payment=success&session_id={CHECKOUT_SESSION_ID}";
        String cancelUrl = frontendBase + "/shop/orders/" + orderId + "?payment=cancelled";

        // Stripe Checkout requires expires_at at least 30 minutes in the future
        long expiresEpoch = Instant.now().plus(31, ChronoUnit.MINUTES).getEpochSecond();
        LocalDateTime attemptExpiresAt = now.plusMinutes(31);

        String idempotencyKey = normalizeOptionalKey(
                headerIdempotencyKey,
                "stripe-order-" + orderId + "-" + totalCents + "-" + Instant.now().getEpochSecond() / 60
        );

        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("referenceType", PaymentReferenceType.SHOP_ORDER.name());
        metadata.put("orderId", String.valueOf(orderId));
        metadata.put("orderCode", order.getOrderCode() != null ? order.getOrderCode() : "");
        metadata.put("userId", String.valueOf(userId));

        StripeApiClient.StripeSessionResult stripeRes = stripeApiClient.createCheckoutSession(
                "IllitOne Shop Order " + (order.getOrderCode() != null ? order.getOrderCode() : "#" + orderId),
                summary,
                totalCents,
                successUrl,
                cancelUrl,
                expiresEpoch,
                "order:" + orderId,
                idempotencyKey,
                metadata
        );

        order.setPaymentMethod(PaymentMethod.STRIPE.name());
        order.setStripeCheckoutSessionId(stripeRes.id());
        orderRepository.save(order);

        PaymentAttempt attempt = saveAttemptSafely(PaymentAttempt.builder()
                .user(order.getUser())
                .provider("STRIPE")
                .referenceType(PaymentReferenceType.SHOP_ORDER.name())
                .referenceId(orderId)
                .checkoutSessionId(stripeRes.id())
                .paymentIntentId(stripeRes.paymentIntentId())
                .idempotencyKey(idempotencyKey)
                .amountCents(totalCents)
                .currency("usd")
                .status(PaymentAttemptStatus.PENDING.name())
                .checkoutUrl(stripeRes.url())
                .expiresAt(attemptExpiresAt)
                .build());

        return toSessionResponse(attempt);
    }

    @Transactional
    public StripeCheckoutSessionResponse createJellyTopupSession(
            Integer userId,
            CreateJellyTopupSessionRequest request,
            String headerIdempotencyKey
    ) {
        String packKey = request.packId().trim().toLowerCase(Locale.ROOT);
        JellyPackResponse pack = walletService.getOfficialPacks().stream()
                .filter(p -> p.packId().equalsIgnoreCase(packKey))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Unknown Jelly pack: " + request.packId()));

        int priceCents = pack.priceCents();
        if (priceCents < STRIPE_MIN_AMOUNT_CENTS) {
            throw new BadRequestException("Jelly pack price must be at least $0.50 USD");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));

        String frontendBase = stripeProperties.normalizedFrontendBaseUrl();
        String successUrl = frontendBase + "/jelly?topup=success&session_id={CHECKOUT_SESSION_ID}";
        String cancelUrl = frontendBase + "/jelly?topup=cancelled";

        long expiresEpoch = Instant.now().plus(31, ChronoUnit.MINUTES).getEpochSecond();
        LocalDateTime attemptExpiresAt = LocalDateTime.now().plusMinutes(31);

        String resolvedHeader = (headerIdempotencyKey != null && !headerIdempotencyKey.isBlank())
                ? headerIdempotencyKey
                : request.idempotencyKey();
        String idempotencyKey = normalizeOptionalKey(
                resolvedHeader,
                "stripe-jelly-" + userId + "-" + pack.packId() + "-" + System.currentTimeMillis()
        );

        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("referenceType", PaymentReferenceType.WALLET_TOPUP.name());
        metadata.put("packId", pack.packId());
        metadata.put("totalJelly", String.valueOf(pack.totalJelly()));
        metadata.put("userId", String.valueOf(userId));

        StripeApiClient.StripeSessionResult stripeRes = stripeApiClient.createCheckoutSession(
                "IllitOne " + pack.name() + " (" + pack.totalJelly() + " Jelly)",
                pack.bonusJelly() > 0
                        ? pack.jellyAmount() + " Jelly + " + pack.bonusJelly() + " Bonus Jelly"
                        : pack.jellyAmount() + " Jelly for IllitOne Shop & DM",
                priceCents,
                successUrl,
                cancelUrl,
                expiresEpoch,
                "jelly:" + userId + ":" + pack.packId(),
                idempotencyKey,
                metadata
        );

        PaymentAttempt attempt = saveAttemptSafely(PaymentAttempt.builder()
                .user(user)
                .provider("STRIPE")
                .referenceType(PaymentReferenceType.WALLET_TOPUP.name())
                .referenceId(null)
                .packId(pack.packId())
                .checkoutSessionId(stripeRes.id())
                .paymentIntentId(stripeRes.paymentIntentId())
                .idempotencyKey(idempotencyKey)
                .amountCents(priceCents)
                .currency("usd")
                .status(PaymentAttemptStatus.PENDING.name())
                .checkoutUrl(stripeRes.url())
                .expiresAt(attemptExpiresAt)
                .build());

        return toSessionResponse(attempt);
    }

    @Transactional
    public StripeVerifySessionResponse verifyAndSyncSession(Integer userId, String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new BadRequestException("sessionId is required");
        }
        String trimmedSessionId = sessionId.trim();

        PaymentAttempt attempt = paymentAttemptRepository.findByCheckoutSessionId(trimmedSessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment session not found: " + trimmedSessionId));
        if (attempt.getUser() == null || !userId.equals(attempt.getUser().getId())) {
            throw new ForbiddenException("You do not have permission to verify this payment session");
        }

        if (PaymentAttemptStatus.SUCCEEDED.name().equalsIgnoreCase(attempt.getStatus())) {
            return new StripeVerifySessionResponse(
                    attempt.getCheckoutSessionId(),
                    attempt.getStatus(),
                    "paid",
                    attempt.getReferenceType(),
                    attempt.getReferenceId(),
                    attempt.getPackId(),
                    true
            );
        }

        StripeApiClient.StripeSessionResult remote = stripeApiClient.retrieveCheckoutSession(trimmedSessionId);
        if ("paid".equalsIgnoreCase(remote.paymentStatus())) {
            PaymentAttempt updated = completeCheckoutSession(
                    trimmedSessionId,
                    remote.paymentIntentId(),
                    remote.amountTotal()
            );
            return new StripeVerifySessionResponse(
                    updated.getCheckoutSessionId(),
                    updated.getStatus(),
                    remote.paymentStatus(),
                    updated.getReferenceType(),
                    updated.getReferenceId(),
                    updated.getPackId(),
                    true
            );
        }

        if ("expired".equalsIgnoreCase(remote.status())
                && PaymentAttemptStatus.PENDING.name().equalsIgnoreCase(attempt.getStatus())) {
            attempt.setStatus(PaymentAttemptStatus.EXPIRED.name());
            paymentAttemptRepository.save(attempt);
        }

        return new StripeVerifySessionResponse(
                attempt.getCheckoutSessionId(),
                attempt.getStatus(),
                remote.paymentStatus() != null ? remote.paymentStatus() : "unpaid",
                attempt.getReferenceType(),
                attempt.getReferenceId(),
                attempt.getPackId(),
                false
        );
    }

    @Transactional
    public void handleWebhook(String rawPayload, String signatureHeader) {
        webhookVerifier.verifySignature(
                rawPayload,
                signatureHeader,
                stripeProperties.getWebhookSecret() != null ? stripeProperties.getWebhookSecret().trim() : "",
                stripeProperties.getWebhookToleranceSeconds()
        );

        JsonNode event;
        try {
            event = objectMapper.readTree(rawPayload);
        } catch (Exception ex) {
            throw new BadRequestException("Invalid JSON webhook payload");
        }

        String eventType = event.path("type").asString("");
        JsonNode dataObject = event.path("data").path("object");

        if ("checkout.session.completed".equals(eventType)
                || "checkout.session.async_payment_succeeded".equals(eventType)) {
            String sessionId = dataObject.path("id").asString("");
            String paymentStatus = dataObject.path("payment_status").asString("");
            if (!sessionId.isBlank() && "paid".equalsIgnoreCase(paymentStatus)) {
                String paymentIntentId = extractPaymentIntentId(dataObject);
                Long amountTotal = dataObject.path("amount_total").isNumber()
                        ? dataObject.path("amount_total").asLong()
                        : null;
                completeCheckoutSession(sessionId, paymentIntentId, amountTotal);
            }
        } else if ("checkout.session.expired".equals(eventType)) {
            String sessionId = dataObject.path("id").asString("");
            if (!sessionId.isBlank()) {
                paymentAttemptRepository.findByCheckoutSessionIdForUpdate(sessionId).ifPresent(attempt -> {
                    if (PaymentAttemptStatus.PENDING.name().equalsIgnoreCase(attempt.getStatus())) {
                        attempt.setStatus(PaymentAttemptStatus.EXPIRED.name());
                        paymentAttemptRepository.save(attempt);
                    }
                });
            }
        } else if ("charge.refunded".equals(eventType)) {
            String paymentIntentId = extractPaymentIntentId(dataObject);
            if (paymentIntentId != null && !paymentIntentId.isBlank()) {
                paymentAttemptRepository.findByPaymentIntentId(paymentIntentId).ifPresent(attempt -> {
                    if (!PaymentAttemptStatus.REFUNDED.name().equalsIgnoreCase(attempt.getStatus())) {
                        attempt.setStatus(PaymentAttemptStatus.REFUNDED.name());
                        paymentAttemptRepository.save(attempt);
                    }
                });
            }
        } else {
            log.debug("Ignoring unhandled Stripe event type: {}", eventType);
        }
    }

    private PaymentAttempt completeCheckoutSession(String sessionId, String paymentIntentId, Long amountTotalCents) {
        PaymentAttempt attempt = paymentAttemptRepository.findByCheckoutSessionIdForUpdate(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("PaymentAttempt not found for session: " + sessionId));

        if (PaymentAttemptStatus.SUCCEEDED.name().equalsIgnoreCase(attempt.getStatus())) {
            return attempt;
        }
        if (PaymentAttemptStatus.REFUNDED.name().equalsIgnoreCase(attempt.getStatus())) {
            return attempt;
        }

        if (amountTotalCents != null && !Long.valueOf(attempt.getAmountCents()).equals(amountTotalCents)) {
            attempt.setStatus(PaymentAttemptStatus.FAILED.name());
            attempt.setFailureReason(
                    "Stripe amount mismatch: expected " + attempt.getAmountCents() + ", got " + amountTotalCents
            );
            paymentAttemptRepository.save(attempt);
            throw new BadRequestException("Stripe payment amount mismatch");
        }

        if (PaymentReferenceType.SHOP_ORDER.name().equalsIgnoreCase(attempt.getReferenceType())) {
            if (attempt.getReferenceId() == null) {
                throw new BadRequestException("Missing order referenceId for Stripe session: " + sessionId);
            }
            orderService.markOrderPaidFromStripe(attempt.getReferenceId(), sessionId, paymentIntentId);
        } else if (PaymentReferenceType.WALLET_TOPUP.name().equalsIgnoreCase(attempt.getReferenceType())) {
            if (attempt.getUser() == null || attempt.getPackId() == null) {
                throw new BadRequestException("Missing user or packId for Stripe top-up session: " + sessionId);
            }
            walletService.creditFromStripeTopup(
                    attempt.getUser().getId(),
                    attempt.getPackId(),
                    sessionId,
                    paymentIntentId
            );
        } else {
            throw new BadRequestException("Unsupported payment referenceType: " + attempt.getReferenceType());
        }

        if (paymentIntentId != null && !paymentIntentId.isBlank()) {
            attempt.setPaymentIntentId(paymentIntentId);
        }
        attempt.setStatus(PaymentAttemptStatus.SUCCEEDED.name());
        attempt.setCompletedAt(LocalDateTime.now());
        attempt.setFailureReason(null);
        return paymentAttemptRepository.save(attempt);
    }

    private PaymentAttempt saveAttemptSafely(PaymentAttempt attempt) {
        try {
            return paymentAttemptRepository.save(attempt);
        } catch (DataIntegrityViolationException ex) {
            return paymentAttemptRepository.findByCheckoutSessionId(attempt.getCheckoutSessionId())
                    .orElseThrow(() -> ex);
        }
    }

    private StripeCheckoutSessionResponse toSessionResponse(PaymentAttempt attempt) {
        return new StripeCheckoutSessionResponse(
                attempt.getCheckoutSessionId(),
                attempt.getCheckoutUrl(),
                attempt.getStatus(),
                attempt.getReferenceType(),
                attempt.getReferenceId(),
                attempt.getPackId(),
                attempt.getAmountCents(),
                attempt.getCurrency(),
                attempt.getExpiresAt()
        );
    }

    private String normalizeOptionalKey(String candidate, String fallback) {
        String resolved = (candidate != null && !candidate.isBlank()) ? candidate.trim() : fallback;
        return resolved.length() > 120 ? resolved.substring(0, 120) : resolved;
    }

    private String extractPaymentIntentId(JsonNode obj) {
        if (obj == null || obj.isMissingNode() || obj.isNull()) {
            return null;
        }
        JsonNode pi = obj.path("payment_intent");
        if (pi.isObject()) {
            String nested = pi.path("id").asString("");
            return nested.isBlank() ? null : nested;
        }
        String str = pi.asString("");
        return str.isBlank() ? null : str;
    }
}
