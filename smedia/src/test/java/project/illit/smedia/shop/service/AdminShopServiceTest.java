package project.illit.smedia.shop.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import project.illit.smedia.audit.entity.AuditAction;
import project.illit.smedia.audit.service.AuditLogService;
import project.illit.smedia.common.exception.BadRequestException;
import project.illit.smedia.fandom.repository.OfficialFandomRepository;
import project.illit.smedia.shop.dto.AdminUpdateOrderStatusRequest;
import project.illit.smedia.shop.dto.OrderResponse;
import project.illit.smedia.shop.dto.ReviewResponse;
import project.illit.smedia.shop.entity.OrderStatus;
import project.illit.smedia.shop.entity.Product;
import project.illit.smedia.shop.entity.ProductReview;
import project.illit.smedia.shop.entity.ShopOrder;
import project.illit.smedia.shop.repository.CategoryRepository;
import project.illit.smedia.shop.repository.ProductOptionRepository;
import project.illit.smedia.shop.repository.ProductRepository;
import project.illit.smedia.shop.repository.ProductReviewRepository;
import project.illit.smedia.shop.repository.ProductSkuRepository;
import project.illit.smedia.shop.repository.ProductValueRepository;
import project.illit.smedia.shop.repository.ShopOrderRepository;
import project.illit.smedia.shop.repository.VoucherRepository;
import project.illit.smedia.user.entity.User;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminShopServiceTest {

    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private ProductOptionRepository optionRepository;
    @Mock
    private ProductValueRepository valueRepository;
    @Mock
    private ProductSkuRepository skuRepository;
    @Mock
    private ShopOrderRepository orderRepository;
    @Mock
    private VoucherRepository voucherRepository;
    @Mock
    private ProductReviewRepository reviewRepository;
    @Mock
    private OfficialFandomRepository fandomRepository;
    @Mock
    private ShopCatalogService catalogService;
    @Mock
    private OrderService orderService;
    @Mock
    private ProductReviewService reviewService;
    @Mock
    private AuditLogService auditLogService;

    private AdminShopService adminShopService;

    @BeforeEach
    void setUp() {
        adminShopService = new AdminShopService(
                categoryRepository,
                productRepository,
                optionRepository,
                valueRepository,
                skuRepository,
                orderRepository,
                voucherRepository,
                reviewRepository,
                fandomRepository,
                catalogService,
                orderService,
                reviewService
        );
        adminShopService.setAuditLogService(auditLogService);
    }

    @Test
    void updateOrderStatusRequiresTrackingNumberForShippingAndLogsAudit() {
        User fan = User.builder().id(2).name("GLLIT_Global").build();
        ShopOrder packingOrder = ShopOrder.builder()
                .id(42L)
                .user(fan)
                .orderCode("WEV-SH-20261208-000042")
                .status(OrderStatus.PACKING.name())
                .build();

        when(orderRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(packingOrder));

        assertThatThrownBy(() -> adminShopService.updateOrderStatus(
                42L, new AdminUpdateOrderStatusRequest("SHIPPING", null, null)
        )).isInstanceOf(BadRequestException.class)
                .hasMessageContaining("trackingNumber");

        when(orderRepository.save(any(ShopOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderService.toOrderResponse(any(ShopOrder.class))).thenAnswer(inv ->
                OrderResponse.from(inv.getArgument(0), List.of())
        );

        OrderResponse shipped = adminShopService.updateOrderStatus(
                42L, new AdminUpdateOrderStatusRequest("SHIPPING", "KR-EMS-998877", null)
        );

        assertThat(shipped.status()).isEqualTo(OrderStatus.SHIPPING.name());
        assertThat(shipped.trackingNumber()).isEqualTo("KR-EMS-998877");
        verify(auditLogService).record(eq(AuditAction.UPDATE_SHOP_ORDER_STATUS), eq("order"), eq(42), any(), any());
        verify(orderService).notifyOrderStatus(eq(2), eq(packingOrder), any(), any());
    }

    @Test
    void updateReviewVisibilityRecomputesRatingAndRecordsAudit() {
        Product product = Product.builder().id(10).name("ILLIT Album").build();
        ProductReview review = ProductReview.builder()
                .id(99L)
                .product(product)
                .rating(1)
                .content("Spam")
                .isHidden(false)
                .build();

        when(reviewRepository.findWithProductById(99L)).thenReturn(Optional.of(review));
        when(reviewRepository.save(any(ProductReview.class))).thenAnswer(inv -> inv.getArgument(0));

        ReviewResponse updated = adminShopService.updateReviewVisibility(99L, true);

        assertThat(updated.isHidden()).isTrue();
        verify(reviewService).recomputeProductRatingStats(10);
        verify(auditLogService).record(eq(AuditAction.MODERATE_SHOP_REVIEW), eq("product_review"), eq(99), any(), any());
    }
}
