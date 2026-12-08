package project.illit.smedia.shop.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.common.exception.ConflictException;
import project.illit.smedia.common.exception.ForbiddenException;
import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.fandom.repository.FandomMemberRepository;
import project.illit.smedia.notification.service.NotificationService;
import project.illit.smedia.shop.config.ShopProperties;
import project.illit.smedia.shop.dto.AddCartItemRequest;
import project.illit.smedia.shop.dto.CancelOrderRequest;
import project.illit.smedia.shop.dto.CreateOrderRequest;
import project.illit.smedia.shop.dto.CreateReviewRequest;
import project.illit.smedia.shop.dto.OrderResponse;
import project.illit.smedia.shop.dto.ReviewResponse;
import project.illit.smedia.shop.entity.DiscountType;
import project.illit.smedia.shop.entity.OrderItem;
import project.illit.smedia.shop.entity.OrderStatus;
import project.illit.smedia.shop.entity.PaymentMethod;
import project.illit.smedia.shop.entity.PaymentStatus;
import project.illit.smedia.shop.entity.Product;
import project.illit.smedia.shop.entity.ProductReview;
import project.illit.smedia.shop.entity.ProductSku;
import project.illit.smedia.shop.entity.SaleType;
import project.illit.smedia.shop.entity.ShopOrder;
import project.illit.smedia.shop.entity.Voucher;
import project.illit.smedia.shop.entity.VoucherUsage;
import project.illit.smedia.shop.repository.CartItemRepository;
import project.illit.smedia.shop.repository.OrderItemRepository;
import project.illit.smedia.shop.repository.ProductRepository;
import project.illit.smedia.shop.repository.ProductReviewRepository;
import project.illit.smedia.shop.repository.ProductSkuRepository;
import project.illit.smedia.shop.repository.ShopOrderRepository;
import project.illit.smedia.shop.repository.VoucherRepository;
import project.illit.smedia.shop.repository.VoucherUsageRepository;
import project.illit.smedia.user.entity.User;
import project.illit.smedia.user.repository.UserRepository;
import project.illit.smedia.wallet.service.WalletService;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderAndReviewServiceTest {

    @Mock
    private ShopOrderRepository orderRepository;
    @Mock
    private OrderItemRepository orderItemRepository;
    @Mock
    private CartItemRepository cartItemRepository;
    @Mock
    private ProductSkuRepository skuRepository;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private ProductReviewRepository reviewRepository;
    @Mock
    private VoucherRepository voucherRepository;
    @Mock
    private VoucherUsageRepository voucherUsageRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private FandomMemberRepository fandomMemberRepository;
    @Mock
    private WalletService walletService;
    @Mock
    private NotificationService notificationService;

    private VoucherService voucherService;
    private OrderService orderService;
    private ProductReviewService reviewService;

    private User fan;
    private User otherUser;
    private OfficialFandom illit;
    private Product album;
    private ProductSku sku;

    @BeforeEach
    void setUp() {
        ShopProperties props = new ShopProperties();
        voucherService = new VoucherService(
                voucherRepository,
                voucherUsageRepository,
                cartItemRepository,
                skuRepository,
                walletService,
                props
        );
        orderService = new OrderService(
                orderRepository,
                orderItemRepository,
                cartItemRepository,
                skuRepository,
                productRepository,
                reviewRepository,
                voucherRepository,
                voucherUsageRepository,
                userRepository,
                fandomMemberRepository,
                voucherService,
                walletService,
                props
        );
        orderService.setNotificationService(notificationService);
        reviewService = new ProductReviewService(reviewRepository, orderItemRepository, productRepository);

        fan = User.builder().id(2).name("GLLIT_Global").isActive(true).build();
        otherUser = User.builder().id(99).name("Other Fan").isActive(true).build();
        illit = OfficialFandom.builder().id(1).name("ILLIT").status("ACTIVE").build();
        album = Product.builder()
                .id(10)
                .fandom(illit)
                .name("ILLIT Mini Album")
                .slug("illit-mini-album")
                .basePrice(3000)
                .saleType(SaleType.STANDARD.name())
                .maxPerOrder(5)
                .isPublished(true)
                .build();
        sku = ProductSku.builder()
                .id(101)
                .product(album)
                .code("ILLIT-TO")
                .price(3000)
                .stock(10)
                .attributeCombination(Map.of("Version", "TO"))
                .isActive(true)
                .build();
    }

    @Test
    void createOrderWithWalletJellyAndVoucherSucceedsAndSnapshotsItems() {
        Voucher voucher = Voucher.builder()
                .id(5)
                .code("WEVERSE10")
                .discountType(DiscountType.PERCENT.name())
                .discountValue(10)
                .maxDiscountAmount(1500)
                .minOrderValue(2000)
                .totalUsageLimit(100)
                .usedCount(0)
                .userUsageLimit(2)
                .startAt(LocalDateTime.now().minusDays(1))
                .endAt(LocalDateTime.now().plusDays(10))
                .isActive(true)
                .build();

        when(orderRepository.findByIdempotencyKey("idem-order-1")).thenReturn(Optional.empty());
        when(userRepository.findById(2)).thenReturn(Optional.of(fan));
        when(skuRepository.findWithProductById(101)).thenReturn(Optional.of(sku));
        when(skuRepository.decrementStockAtomic(eq(101), eq(2), any(LocalDateTime.class))).thenReturn(1);
        when(voucherRepository.findByCodeIgnoreCase("WEVERSE10")).thenReturn(Optional.of(voucher));
        when(voucherUsageRepository.countByVoucher_IdAndUser_Id(5, 2)).thenReturn(0L);
        when(voucherRepository.incrementUsedCountAtomic(eq(5), any(LocalDateTime.class))).thenReturn(1);
        when(orderRepository.save(any(ShopOrder.class))).thenAnswer(inv -> {
            ShopOrder o = inv.getArgument(0);
            if (o.getId() == null) {
                o.setId(501L);
            }
            return o;
        });
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> {
            OrderItem oi = inv.getArgument(0);
            oi.setId(701L);
            return oi;
        });
        // subtotal=6000, discount=600 (10%), shipping=500 -> total=5900 -> 236 J
        when(walletService.calculateRequiredJelly(5900)).thenReturn(236);

        CreateOrderRequest req = new CreateOrderRequest(
                "idem-order-1",
                PaymentMethod.WALLET_JELLY.name(),
                "WEVERSE10",
                "Minh Fan",
                "0901234567",
                "123 Weverse Blvd, Seoul",
                "Leave at door",
                List.of(new AddCartItemRequest(101, 2))
        );

        OrderResponse res = orderService.createOrder(2, req, null);

        assertThat(res.status()).isEqualTo(OrderStatus.PAID.name());
        assertThat(res.paymentStatus()).isEqualTo(PaymentStatus.PAID.name());
        assertThat(res.subtotal()).isEqualTo(6000);
        assertThat(res.discountAmount()).isEqualTo(600);
        assertThat(res.shippingFee()).isEqualTo(500);
        assertThat(res.totalAmount()).isEqualTo(5900);
        assertThat(res.jellyAmount()).isEqualTo(236);
        assertThat(res.items()).hasSize(1);
        assertThat(res.items().get(0).productName()).isEqualTo("ILLIT Mini Album");
        assertThat(res.items().get(0).skuCode()).isEqualTo("ILLIT-TO");
        verify(walletService).debitForOrder(eq(2), eq(236), eq(501L), any(), any());
        // Buy Now should NOT clear user's cart
        verify(cartItemRepository, never()).deleteAllByCart_UserId(anyInt());
    }

    @Test
    void createOrderReplaysSameUserIdempotencyKeyAndRejectsCrossUserKey() {
        ShopOrder existing = ShopOrder.builder()
                .id(88L)
                .user(fan)
                .orderCode("WEV-SH-20261208-ABC123")
                .idempotencyKey("idem-same")
                .subtotal(3000)
                .totalAmount(3500)
                .status(OrderStatus.PAID.name())
                .build();

        when(orderRepository.findByIdempotencyKey("idem-same")).thenReturn(Optional.of(existing));
        when(orderItemRepository.findByOrder_IdOrderByIdAsc(88L)).thenReturn(List.of());

        CreateOrderRequest req = new CreateOrderRequest(
                "idem-same", "COD", null, "Minh", "090", "Addr", null, List.of(new AddCartItemRequest(101, 1))
        );

        OrderResponse replay = orderService.createOrder(2, req, null);
        assertThat(replay.id()).isEqualTo(88L);
        verify(skuRepository, never()).decrementStockAtomic(anyInt(), anyInt(), any());

        assertThatThrownBy(() -> orderService.createOrder(99, req, null))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void createOrderThrows409ConflictWhenAtomicStockDecrementFails() {
        when(orderRepository.findByIdempotencyKey("idem-oos")).thenReturn(Optional.empty());
        when(userRepository.findById(2)).thenReturn(Optional.of(fan));
        when(skuRepository.findWithProductById(101)).thenReturn(Optional.of(sku));
        when(skuRepository.decrementStockAtomic(eq(101), eq(2), any(LocalDateTime.class))).thenReturn(0);

        CreateOrderRequest req = new CreateOrderRequest(
                "idem-oos", "COD", null, "Minh", "090", "Addr", null, List.of(new AddCartItemRequest(101, 2))
        );

        assertThatThrownBy(() -> orderService.createOrder(2, req, null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Insufficient stock");
    }

    @Test
    void cancelPaidOrderRestoresStockVoucherAndRefundsJelly() {
        ShopOrder paidOrder = ShopOrder.builder()
                .id(600L)
                .user(fan)
                .orderCode("WEV-SH-20261208-REFUND")
                .subtotal(3000)
                .discountAmount(500)
                .shippingFee(500)
                .totalAmount(3000)
                .jellyAmount(120)
                .paymentMethod(PaymentMethod.WALLET_JELLY.name())
                .paymentStatus(PaymentStatus.PAID.name())
                .status(OrderStatus.PAID.name())
                .build();
        OrderItem item = OrderItem.builder()
                .id(901L)
                .order(paidOrder)
                .sku(sku)
                .product(album)
                .productName(album.getName())
                .skuCode(sku.getCode())
                .quantity(1)
                .unitPrice(3000)
                .subtotal(3000)
                .build();
        Voucher voucher = Voucher.builder().id(5).code("ILLITWINTER").build();
        VoucherUsage usage = VoucherUsage.builder().id(1L).voucher(voucher).user(fan).order(paidOrder).build();

        when(orderRepository.findByIdForUpdate(600L)).thenReturn(Optional.of(paidOrder));
        when(orderItemRepository.findByOrder_IdOrderByIdAsc(600L)).thenReturn(List.of(item));
        when(voucherUsageRepository.findByOrder_Id(600L)).thenReturn(Optional.of(usage));
        when(orderRepository.save(any(ShopOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(reviewRepository.findByOrderItem_IdIn(List.of(901L))).thenReturn(List.of());

        OrderResponse cancelled = orderService.cancelOrderByUser(2, 600L, new CancelOrderRequest("Changed my mind"));

        assertThat(cancelled.status()).isEqualTo(OrderStatus.REFUNDED.name());
        assertThat(cancelled.paymentStatus()).isEqualTo(PaymentStatus.REFUNDED.name());
        verify(skuRepository).incrementStockAtomic(eq(101), eq(1), any(LocalDateTime.class));
        verify(productRepository).decrementSoldCountAtomic(eq(10), eq(1), any(LocalDateTime.class));
        verify(voucherRepository).decrementUsedCountAtomic(eq(5), any(LocalDateTime.class));
        verify(voucherUsageRepository).delete(usage);
        verify(walletService).creditRefund(eq(2), eq(120), eq(600L), eq("WEV-SH-20261208-REFUND"), any());
    }

    @Test
    void getMyOrderDetailBlocksIdorAccess() {
        ShopOrder otherOrder = ShopOrder.builder().id(777L).user(otherUser).build();
        when(orderRepository.findWithUserById(777L)).thenReturn(Optional.of(otherOrder));

        assertThatThrownBy(() -> orderService.getMyOrderDetail(2, 777L))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void createVerifiedReviewRequiresDeliveredOrderAndRecomputesRating() {
        ShopOrder delivered = ShopOrder.builder()
                .id(800L)
                .user(fan)
                .status(OrderStatus.DELIVERED.name())
                .build();
        OrderItem orderItem = OrderItem.builder()
                .id(801L)
                .order(delivered)
                .product(album)
                .productName(album.getName())
                .skuCode(sku.getCode())
                .quantity(1)
                .unitPrice(3000)
                .subtotal(3000)
                .build();

        when(orderItemRepository.findWithDetailsByIdAndOrder_Id(801L, 800L)).thenReturn(Optional.of(orderItem));
        when(reviewRepository.existsByOrderItem_Id(801L)).thenReturn(false);
        when(reviewRepository.save(any(ProductReview.class))).thenAnswer(inv -> {
            ProductReview r = inv.getArgument(0);
            r.setId(55L);
            return r;
        });
        when(reviewRepository.computeVisibleRatingStats(10))
                .thenReturn(List.<Object[]>of(new Object[]{4.75, 4L}));

        ReviewResponse review = reviewService.createVerifiedReview(
                2, 800L, 801L, new CreateReviewRequest(5, "Amazing photobook quality!", List.of("/sites/weverse/hero/slide-15.webp"))
        );

        assertThat(review.id()).isEqualTo(55L);
        assertThat(review.rating()).isEqualTo(5);
        verify(productRepository).updateRatingStats(eq(10), eq(new BigDecimal("4.75")), eq(4), any(LocalDateTime.class));

        // Non-delivered order should be rejected
        delivered.setStatus(OrderStatus.SHIPPING.name());
        assertThatThrownBy(() -> reviewService.createVerifiedReview(
                2, 800L, 801L, new CreateReviewRequest(5, "Too early", List.of())
        )).isInstanceOf(BadRequestException.class);
    }
}
