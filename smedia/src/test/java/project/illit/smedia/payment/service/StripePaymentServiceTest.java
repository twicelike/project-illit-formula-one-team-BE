package project.illit.smedia.payment.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ForbiddenException;
import project.illit.smedia.payment.config.StripeProperties;
import project.illit.smedia.payment.dto.CreateJellyTopupSessionRequest;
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
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StripePaymentServiceTest {

    private static final String WEBHOOK_SECRET = "whsec_unit_test_secret";

    @Mock
    private StripeApiClient stripeApiClient;
    @Mock
    private PaymentAttemptRepository paymentAttemptRepository;
    @Mock
    private ShopOrderRepository orderRepository;
    @Mock
    private OrderItemRepository orderItemRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private OrderService orderService;
    @Mock
    private WalletService walletService;

    private StripeProperties properties;
    private StripeWebhookVerifier webhookVerifier;
    private StripePaymentService paymentService;
    private User fanUser;

    @BeforeEach
    void setUp() {
        properties = new StripeProperties();
        properties.setSecretKey("sk_test_mock_key");
        properties.setWebhookSecret(WEBHOOK_SECRET);
        properties.setFrontendBaseUrl("http://localhost:3000");

        webhookVerifier = new StripeWebhookVerifier();
        paymentService = new StripePaymentService(
                properties,
                stripeApiClient,
                webhookVerifier,
                paymentAttemptRepository,
                orderRepository,
                orderItemRepository,
                userRepository,
                orderService,
                walletService,
                new ObjectMapper()
        );

        fanUser = User.builder().id(2).name("GLLIT_Global").isActive(true).build();
    }

    @Test
    void createOrderCheckoutSessionCreatesAndPersistsAttempt() {
        ShopOrder order = ShopOrder.builder()
                .id(10L)
                .orderCode("WVS-20261211-0001")
                .user(fanUser)
                .totalAmount(4800)
                .status(OrderStatus.PENDING_PAYMENT.name())
                .paymentMethod(PaymentMethod.WALLET_JELLY.name())
                .expiresAt(LocalDateTime.now().plusMinutes(15))
                .build();

        when(orderRepository.findWithUserById(10L)).thenReturn(Optional.of(order));
        when(paymentAttemptRepository.findFirstByReferenceTypeAndReferenceIdAndStatusOrderByIdDesc(
                PaymentReferenceType.SHOP_ORDER.name(), 10L, PaymentAttemptStatus.PENDING.name()
        )).thenReturn(Optional.empty());
        when(orderItemRepository.findByOrder_IdOrderByIdAsc(10L)).thenReturn(List.of(
                OrderItem.builder().productName("ILLIT Light Stick").quantity(1).build()
        ));
        when(stripeApiClient.createCheckoutSession(
                anyString(), anyString(), eq(4800), anyString(), anyString(), anyLong(), anyString(), anyString(), anyMap()
        )).thenReturn(new StripeApiClient.StripeSessionResult(
                "cs_test_ord_10", "https://checkout.stripe.com/pay/cs_test_ord_10", "open", "unpaid", null, 4800L
        ));
        when(orderRepository.save(any(ShopOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentAttemptRepository.save(any(PaymentAttempt.class))).thenAnswer(inv -> inv.getArgument(0));

        StripeCheckoutSessionResponse res = paymentService.createOrderCheckoutSession(2, 10L, null);

        assertThat(res.sessionId()).isEqualTo("cs_test_ord_10");
        assertThat(res.checkoutUrl()).isEqualTo("https://checkout.stripe.com/pay/cs_test_ord_10");
        assertThat(res.amountCents()).isEqualTo(4800);
        assertThat(order.getPaymentMethod()).isEqualTo(PaymentMethod.STRIPE.name());
        assertThat(order.getStripeCheckoutSessionId()).isEqualTo("cs_test_ord_10");
    }

    @Test
    void createOrderCheckoutSessionReusesActivePendingSession() {
        ShopOrder order = ShopOrder.builder()
                .id(11L)
                .orderCode("WVS-20261211-0002")
                .user(fanUser)
                .totalAmount(3000)
                .status(OrderStatus.PENDING_PAYMENT.name())
                .expiresAt(LocalDateTime.now().plusMinutes(15))
                .build();
        PaymentAttempt existing = PaymentAttempt.builder()
                .user(fanUser)
                .referenceType(PaymentReferenceType.SHOP_ORDER.name())
                .referenceId(11L)
                .checkoutSessionId("cs_test_existing")
                .checkoutUrl("https://checkout.stripe.com/pay/cs_test_existing")
                .amountCents(3000)
                .currency("usd")
                .status(PaymentAttemptStatus.PENDING.name())
                .expiresAt(LocalDateTime.now().plusMinutes(25))
                .build();

        when(orderRepository.findWithUserById(11L)).thenReturn(Optional.of(order));
        when(paymentAttemptRepository.findFirstByReferenceTypeAndReferenceIdAndStatusOrderByIdDesc(
                PaymentReferenceType.SHOP_ORDER.name(), 11L, PaymentAttemptStatus.PENDING.name()
        )).thenReturn(Optional.of(existing));

        StripeCheckoutSessionResponse res = paymentService.createOrderCheckoutSession(2, 11L, null);

        assertThat(res.sessionId()).isEqualTo("cs_test_existing");
        verify(stripeApiClient, never()).createCheckoutSession(
                anyString(), anyString(), anyInt(), anyString(), anyString(), anyLong(), anyString(), anyString(), anyMap()
        );
    }

    @Test
    void createJellyTopupSessionUsesOfficialPackPrice() {
        JellyPackResponse pack = new JellyPackResponse("jelly_50", "50 Jelly Pack", 50, 5, 55, 1250, "POPULAR");
        when(walletService.getOfficialPacks()).thenReturn(List.of(pack));
        when(userRepository.findById(2)).thenReturn(Optional.of(fanUser));
        when(stripeApiClient.createCheckoutSession(
                anyString(), anyString(), eq(1250), anyString(), anyString(), anyLong(), anyString(), anyString(), anyMap()
        )).thenReturn(new StripeApiClient.StripeSessionResult(
                "cs_test_jelly_1", "https://checkout.stripe.com/pay/cs_test_jelly_1", "open", "unpaid", null, 1250L
        ));
        when(paymentAttemptRepository.save(any(PaymentAttempt.class))).thenAnswer(inv -> inv.getArgument(0));

        StripeCheckoutSessionResponse res = paymentService.createJellyTopupSession(
                2, new CreateJellyTopupSessionRequest("jelly_50", null), null
        );

        assertThat(res.sessionId()).isEqualTo("cs_test_jelly_1");
        assertThat(res.referenceType()).isEqualTo(PaymentReferenceType.WALLET_TOPUP.name());
        assertThat(res.packId()).isEqualTo("jelly_50");
        assertThat(res.amountCents()).isEqualTo(1250);
    }

    @Test
    void handleWebhookCompletesOrderAndIsIdempotentOnDuplicates() {
        PaymentAttempt attempt = PaymentAttempt.builder()
                .id(1L)
                .user(fanUser)
                .referenceType(PaymentReferenceType.SHOP_ORDER.name())
                .referenceId(10L)
                .checkoutSessionId("cs_test_ord_10")
                .amountCents(4800)
                .currency("usd")
                .status(PaymentAttemptStatus.PENDING.name())
                .build();

        when(paymentAttemptRepository.findByCheckoutSessionIdForUpdate("cs_test_ord_10"))
                .thenReturn(Optional.of(attempt));
        when(paymentAttemptRepository.save(any(PaymentAttempt.class))).thenAnswer(inv -> inv.getArgument(0));

        String payload = """
                {
                  "id": "evt_complete_1",
                  "type": "checkout.session.completed",
                  "data": {
                    "object": {
                      "id": "cs_test_ord_10",
                      "payment_status": "paid",
                      "payment_intent": "pi_test_123",
                      "amount_total": 4800
                    }
                  }
                }
                """;
        long now = Instant.now().getEpochSecond();
        String sigHeader = "t=" + now + ",v1=" + StripeWebhookVerifier.computeHmacSha256Hex(WEBHOOK_SECRET, now + "." + payload);

        paymentService.handleWebhook(payload, sigHeader);

        assertThat(attempt.getStatus()).isEqualTo(PaymentAttemptStatus.SUCCEEDED.name());
        assertThat(attempt.getPaymentIntentId()).isEqualTo("pi_test_123");
        verify(orderService).markOrderPaidFromStripe(10L, "cs_test_ord_10", "pi_test_123");

        // Second identical webhook delivery must be a safe no-op
        paymentService.handleWebhook(payload, sigHeader);
        verify(orderService).markOrderPaidFromStripe(10L, "cs_test_ord_10", "pi_test_123");
    }

    @Test
    void handleWebhookCreditsWalletForTopupAndRejectsAmountMismatch() {
        PaymentAttempt attempt = PaymentAttempt.builder()
                .id(2L)
                .user(fanUser)
                .referenceType(PaymentReferenceType.WALLET_TOPUP.name())
                .packId("jelly_120")
                .checkoutSessionId("cs_test_topup_1")
                .amountCents(3000)
                .currency("usd")
                .status(PaymentAttemptStatus.PENDING.name())
                .build();

        when(paymentAttemptRepository.findByCheckoutSessionIdForUpdate("cs_test_topup_1"))
                .thenReturn(Optional.of(attempt));
        when(paymentAttemptRepository.save(any(PaymentAttempt.class))).thenAnswer(inv -> inv.getArgument(0));

        long now = Instant.now().getEpochSecond();
        String badPayload = "{\"type\":\"checkout.session.completed\",\"data\":{\"object\":{\"id\":\"cs_test_topup_1\",\"payment_status\":\"paid\",\"payment_intent\":\"pi_bad\",\"amount_total\":100}}}";
        String badSig = "t=" + now + ",v1=" + StripeWebhookVerifier.computeHmacSha256Hex(WEBHOOK_SECRET, now + "." + badPayload);

        assertThatThrownBy(() -> paymentService.handleWebhook(badPayload, badSig))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("mismatch");
        verify(walletService, never()).creditFromStripeTopup(anyInt(), anyString(), anyString(), anyString());

        attempt.setStatus(PaymentAttemptStatus.PENDING.name());
        String goodPayload = "{\"type\":\"checkout.session.completed\",\"data\":{\"object\":{\"id\":\"cs_test_topup_1\",\"payment_status\":\"paid\",\"payment_intent\":\"pi_topup_1\",\"amount_total\":3000}}}";
        String goodSig = "t=" + now + ",v1=" + StripeWebhookVerifier.computeHmacSha256Hex(WEBHOOK_SECRET, now + "." + goodPayload);

        paymentService.handleWebhook(goodPayload, goodSig);

        verify(walletService).creditFromStripeTopup(2, "jelly_120", "cs_test_topup_1", "pi_topup_1");
        assertThat(attempt.getStatus()).isEqualTo(PaymentAttemptStatus.SUCCEEDED.name());
    }

    @Test
    void verifyAndSyncSessionEnforcesOwnershipAndSyncsPaidSession() {
        User otherUser = User.builder().id(99).name("Other").build();
        PaymentAttempt foreignAttempt = PaymentAttempt.builder()
                .user(otherUser)
                .checkoutSessionId("cs_other")
                .status(PaymentAttemptStatus.PENDING.name())
                .build();
        when(paymentAttemptRepository.findByCheckoutSessionId("cs_other"))
                .thenReturn(Optional.of(foreignAttempt));

        assertThatThrownBy(() -> paymentService.verifyAndSyncSession(2, "cs_other"))
                .isInstanceOf(ForbiddenException.class);

        PaymentAttempt ownAttempt = PaymentAttempt.builder()
                .user(fanUser)
                .referenceType(PaymentReferenceType.SHOP_ORDER.name())
                .referenceId(55L)
                .checkoutSessionId("cs_own")
                .amountCents(2500)
                .status(PaymentAttemptStatus.PENDING.name())
                .build();
        when(paymentAttemptRepository.findByCheckoutSessionId("cs_own"))
                .thenReturn(Optional.of(ownAttempt));
        when(paymentAttemptRepository.findByCheckoutSessionIdForUpdate("cs_own"))
                .thenReturn(Optional.of(ownAttempt));
        when(stripeApiClient.retrieveCheckoutSession("cs_own")).thenReturn(
                new StripeApiClient.StripeSessionResult("cs_own", null, "complete", "paid", "pi_own", 2500L)
        );
        when(paymentAttemptRepository.save(any(PaymentAttempt.class))).thenAnswer(inv -> inv.getArgument(0));

        StripeVerifySessionResponse res = paymentService.verifyAndSyncSession(2, "cs_own");

        assertThat(res.completed()).isTrue();
        assertThat(res.attemptStatus()).isEqualTo(PaymentAttemptStatus.SUCCEEDED.name());
        verify(orderService).markOrderPaidFromStripe(55L, "cs_own", "pi_own");
    }

    @Test
    void refundPaymentIntentDelegatesToStripeAndUpdatesAttempt() {
        StripeRefundService refundService = new StripeRefundService(
                properties,
                stripeApiClient,
                paymentAttemptRepository
        );
        PaymentAttempt attempt = PaymentAttempt.builder()
                .user(fanUser)
                .checkoutSessionId("cs_ref")
                .paymentIntentId("pi_ref")
                .status(PaymentAttemptStatus.SUCCEEDED.name())
                .build();
        when(stripeApiClient.createRefund("pi_ref", "refund-order-1", "Customer cancelled"))
                .thenReturn("re_test_1");
        when(paymentAttemptRepository.findByPaymentIntentId("pi_ref"))
                .thenReturn(Optional.of(attempt));
        when(paymentAttemptRepository.save(any(PaymentAttempt.class))).thenAnswer(inv -> inv.getArgument(0));

        boolean refunded = refundService.refundPaymentIntent("pi_ref", "refund-order-1", "Customer cancelled");

        assertThat(refunded).isTrue();
        ArgumentCaptor<PaymentAttempt> captor = ArgumentCaptor.forClass(PaymentAttempt.class);
        verify(paymentAttemptRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(PaymentAttemptStatus.REFUNDED.name());
    }
}
