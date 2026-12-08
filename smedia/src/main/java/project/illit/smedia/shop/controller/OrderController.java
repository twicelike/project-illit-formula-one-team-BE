package project.illit.smedia.shop.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import project.illit.smedia.common.dto.ApiResponse;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.ratelimit.RateLimit;
import project.illit.smedia.common.security.CustomUserDetails;
import project.illit.smedia.shop.dto.CancelOrderRequest;
import project.illit.smedia.shop.dto.CreateOrderRequest;
import project.illit.smedia.shop.dto.CreateReviewRequest;
import project.illit.smedia.shop.dto.OrderResponse;
import project.illit.smedia.shop.dto.PayOrderRequest;
import project.illit.smedia.shop.dto.ReviewResponse;
import project.illit.smedia.shop.dto.VoucherPreviewRequest;
import project.illit.smedia.shop.dto.VoucherPreviewResponse;
import project.illit.smedia.shop.service.OrderService;
import project.illit.smedia.shop.service.ProductReviewService;
import project.illit.smedia.shop.service.VoucherService;

@RestController
@RequestMapping("/api/v1/shop")
@RequiredArgsConstructor
public class OrderController {

    private final VoucherService voucherService;
    private final OrderService orderService;
    private final ProductReviewService reviewService;

    @RateLimit(limit = 30, windowSeconds = 60, name = "shop-voucher-preview")
    @PostMapping("/vouchers/preview")
    public ResponseEntity<ApiResponse<VoucherPreviewResponse>> previewVoucher(
            @AuthenticationPrincipal CustomUserDetails principal,
            @Valid @RequestBody VoucherPreviewRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                voucherService.previewVoucher(principal.getId(), request)
        ));
    }

    @RateLimit(limit = 10, windowSeconds = 60, name = "shop-orders-create")
    @PostMapping("/orders")
    public ResponseEntity<ApiResponse<OrderResponse>> createOrder(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestHeader(value = "Idempotency-Key", required = false) String headerIdempotencyKey,
            @Valid @RequestBody CreateOrderRequest request
    ) {
        OrderResponse created = orderService.createOrder(principal.getId(), request, headerIdempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Order placed successfully", created));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "shop-orders-me")
    @GetMapping("/orders/me")
    public ResponseEntity<ApiResponse<PageResponse<OrderResponse>>> getMyOrders(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100));
        return ResponseEntity.ok(ApiResponse.ok(
                orderService.getMyOrders(principal.getId(), status, pageable)
        ));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "shop-orders-detail")
    @GetMapping("/orders/{orderId}")
    public ResponseEntity<ApiResponse<OrderResponse>> getMyOrderDetail(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable Long orderId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                orderService.getMyOrderDetail(principal.getId(), orderId)
        ));
    }

    @RateLimit(limit = 10, windowSeconds = 60, name = "shop-orders-pay")
    @PostMapping("/orders/{orderId}/pay")
    public ResponseEntity<ApiResponse<OrderResponse>> payOrder(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable Long orderId,
            @Valid @RequestBody(required = false) PayOrderRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Order payment completed",
                orderService.payOrder(principal.getId(), orderId, request)
        ));
    }

    @RateLimit(limit = 10, windowSeconds = 60, name = "shop-orders-cancel")
    @PostMapping("/orders/{orderId}/cancel")
    public ResponseEntity<ApiResponse<OrderResponse>> cancelOrder(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable Long orderId,
            @Valid @RequestBody(required = false) CancelOrderRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Order cancelled",
                orderService.cancelOrderByUser(principal.getId(), orderId, request)
        ));
    }

    @RateLimit(limit = 15, windowSeconds = 60, name = "shop-orders-confirm-delivery")
    @PostMapping("/orders/{orderId}/confirm-delivery")
    public ResponseEntity<ApiResponse<OrderResponse>> confirmDelivery(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable Long orderId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Order delivery confirmed",
                orderService.confirmDelivery(principal.getId(), orderId)
        ));
    }

    @RateLimit(limit = 10, windowSeconds = 60, name = "shop-orders-review")
    @PostMapping("/orders/{orderId}/items/{orderItemId}/review")
    public ResponseEntity<ApiResponse<ReviewResponse>> createReview(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable Long orderId,
            @PathVariable Long orderItemId,
            @Valid @RequestBody CreateReviewRequest request
    ) {
        ReviewResponse review = reviewService.createVerifiedReview(principal.getId(), orderId, orderItemId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Review submitted successfully", review));
    }
}
