package project.illit.smedia.shop.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import project.illit.smedia.common.dto.ApiResponse;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.ratelimit.RateLimit;
import project.illit.smedia.shop.dto.AdminCategoryRequest;
import project.illit.smedia.shop.dto.AdminProductOptionRequest;
import project.illit.smedia.shop.dto.AdminProductRequest;
import project.illit.smedia.shop.dto.AdminProductSkuRequest;
import project.illit.smedia.shop.dto.AdminPublishProductRequest;
import project.illit.smedia.shop.dto.AdminReviewVisibilityRequest;
import project.illit.smedia.shop.dto.AdminToggleActiveRequest;
import project.illit.smedia.shop.dto.AdminUpdateOrderStatusRequest;
import project.illit.smedia.shop.dto.AdminVoucherRequest;
import project.illit.smedia.shop.dto.CategoryResponse;
import project.illit.smedia.shop.dto.OrderResponse;
import project.illit.smedia.shop.dto.ProductDetailResponse;
import project.illit.smedia.shop.dto.ProductOptionResponse;
import project.illit.smedia.shop.dto.ProductSkuResponse;
import project.illit.smedia.shop.dto.ProductSummaryResponse;
import project.illit.smedia.shop.dto.ReviewResponse;
import project.illit.smedia.shop.dto.ShopAnalyticsOverviewResponse;
import project.illit.smedia.shop.dto.VoucherResponse;
import project.illit.smedia.shop.service.AdminShopService;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/shop")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminShopController {

    private final AdminShopService adminShopService;

    // ==================== CATEGORIES ====================

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-categories-list")
    @GetMapping("/categories")
    public ResponseEntity<ApiResponse<List<CategoryResponse>>> listCategories() {
        return ResponseEntity.ok(ApiResponse.ok(adminShopService.listAllCategories()));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-categories-create")
    @PostMapping("/categories")
    public ResponseEntity<ApiResponse<CategoryResponse>> createCategory(
            @Valid @RequestBody AdminCategoryRequest request
    ) {
        CategoryResponse created = adminShopService.createCategory(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Category created", created));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-categories-update")
    @PutMapping("/categories/{categoryId}")
    public ResponseEntity<ApiResponse<CategoryResponse>> updateCategory(
            @PathVariable Integer categoryId,
            @Valid @RequestBody AdminCategoryRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Category updated",
                adminShopService.updateCategory(categoryId, request)
        ));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-categories-delete")
    @DeleteMapping("/categories/{categoryId}")
    public ResponseEntity<ApiResponse<Void>> deleteCategory(@PathVariable Integer categoryId) {
        adminShopService.deleteCategory(categoryId);
        return ResponseEntity.ok(ApiResponse.ok("Category deleted"));
    }

    // ==================== PRODUCTS ====================

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-products-list")
    @GetMapping("/products")
    public ResponseEntity<ApiResponse<PageResponse<ProductSummaryResponse>>> listProducts(
            @RequestParam(required = false) Integer fandomId,
            @RequestParam(required = false) Boolean isPublished,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(
                Math.max(0, page),
                Math.min(Math.max(1, size), 100),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))
        );
        return ResponseEntity.ok(ApiResponse.ok(
                adminShopService.listProductsForAdmin(fandomId, isPublished, q, pageable)
        ));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-products-detail")
    @GetMapping("/products/{productId}")
    public ResponseEntity<ApiResponse<ProductDetailResponse>> getProductDetail(@PathVariable Integer productId) {
        return ResponseEntity.ok(ApiResponse.ok(adminShopService.getProductDetailForAdmin(productId)));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-products-create")
    @PostMapping("/products")
    public ResponseEntity<ApiResponse<ProductDetailResponse>> createProduct(
            @Valid @RequestBody AdminProductRequest request
    ) {
        ProductDetailResponse created = adminShopService.createProduct(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Product created", created));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-products-update")
    @PutMapping("/products/{productId}")
    public ResponseEntity<ApiResponse<ProductDetailResponse>> updateProduct(
            @PathVariable Integer productId,
            @Valid @RequestBody AdminProductRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Product updated",
                adminShopService.updateProduct(productId, request)
        ));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-products-publish")
    @PatchMapping("/products/{productId}/publish")
    public ResponseEntity<ApiResponse<ProductDetailResponse>> updateProductPublishStatus(
            @PathVariable Integer productId,
            @Valid @RequestBody AdminPublishProductRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Product publish status updated",
                adminShopService.updateProductPublishStatus(productId, request.isPublished())
        ));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-products-delete")
    @DeleteMapping("/products/{productId}")
    public ResponseEntity<ApiResponse<Void>> deleteProduct(@PathVariable Integer productId) {
        adminShopService.softDeleteProduct(productId);
        return ResponseEntity.ok(ApiResponse.ok("Product soft-deleted"));
    }

    // ==================== OPTIONS & SKUS ====================

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-options-create")
    @PostMapping("/products/{productId}/options")
    public ResponseEntity<ApiResponse<ProductOptionResponse>> createOption(
            @PathVariable Integer productId,
            @Valid @RequestBody AdminProductOptionRequest request
    ) {
        ProductOptionResponse created = adminShopService.createProductOption(productId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Product option created", created));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-options-delete")
    @DeleteMapping("/products/{productId}/options/{optionId}")
    public ResponseEntity<ApiResponse<Void>> deleteOption(
            @PathVariable Integer productId,
            @PathVariable Integer optionId
    ) {
        adminShopService.deleteProductOption(productId, optionId);
        return ResponseEntity.ok(ApiResponse.ok("Product option deleted"));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-skus-create")
    @PostMapping("/products/{productId}/skus")
    public ResponseEntity<ApiResponse<ProductSkuResponse>> createSku(
            @PathVariable Integer productId,
            @Valid @RequestBody AdminProductSkuRequest request
    ) {
        ProductSkuResponse created = adminShopService.createProductSku(productId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("SKU created", created));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-skus-update")
    @PutMapping("/products/{productId}/skus/{skuId}")
    public ResponseEntity<ApiResponse<ProductSkuResponse>> updateSku(
            @PathVariable Integer productId,
            @PathVariable Integer skuId,
            @Valid @RequestBody AdminProductSkuRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "SKU updated",
                adminShopService.updateProductSku(productId, skuId, request)
        ));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-skus-delete")
    @DeleteMapping("/products/{productId}/skus/{skuId}")
    public ResponseEntity<ApiResponse<Void>> deactivateSku(
            @PathVariable Integer productId,
            @PathVariable Integer skuId
    ) {
        adminShopService.deactivateProductSku(productId, skuId);
        return ResponseEntity.ok(ApiResponse.ok("SKU deactivated"));
    }

    // ==================== ORDERS ====================

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-orders-list")
    @GetMapping("/orders")
    public ResponseEntity<ApiResponse<PageResponse<OrderResponse>>> listOrders(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String paymentStatus,
            @RequestParam(required = false) String orderCode,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(
                Math.max(0, page),
                Math.min(Math.max(1, size), 100),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))
        );
        return ResponseEntity.ok(ApiResponse.ok(
                adminShopService.listOrdersForAdmin(status, paymentStatus, orderCode, from, to, pageable)
        ));
    }

    @RateLimit(limit = 30, windowSeconds = 60, name = "admin-shop-orders-status")
    @PatchMapping("/orders/{orderId}/status")
    public ResponseEntity<ApiResponse<OrderResponse>> updateOrderStatus(
            @PathVariable Long orderId,
            @Valid @RequestBody AdminUpdateOrderStatusRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Order status updated",
                adminShopService.updateOrderStatus(orderId, request)
        ));
    }

    // ==================== VOUCHERS ====================

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-vouchers-list")
    @GetMapping("/vouchers")
    public ResponseEntity<ApiResponse<List<VoucherResponse>>> listVouchers() {
        return ResponseEntity.ok(ApiResponse.ok(adminShopService.listAllVouchers()));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-vouchers-create")
    @PostMapping("/vouchers")
    public ResponseEntity<ApiResponse<VoucherResponse>> createVoucher(
            @Valid @RequestBody AdminVoucherRequest request
    ) {
        VoucherResponse created = adminShopService.createVoucher(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Voucher created", created));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-vouchers-update")
    @PutMapping("/vouchers/{voucherId}")
    public ResponseEntity<ApiResponse<VoucherResponse>> updateVoucher(
            @PathVariable Integer voucherId,
            @Valid @RequestBody AdminVoucherRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Voucher updated",
                adminShopService.updateVoucher(voucherId, request)
        ));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-vouchers-toggle")
    @PatchMapping("/vouchers/{voucherId}/active")
    public ResponseEntity<ApiResponse<VoucherResponse>> toggleVoucherActive(
            @PathVariable Integer voucherId,
            @Valid @RequestBody AdminToggleActiveRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Voucher status updated",
                adminShopService.toggleVoucherActive(voucherId, request.isActive())
        ));
    }

    // ==================== REVIEWS ====================

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-reviews-list")
    @GetMapping("/reviews")
    public ResponseEntity<ApiResponse<PageResponse<ReviewResponse>>> listReviews(
            @RequestParam(required = false) Boolean isHidden,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100));
        return ResponseEntity.ok(ApiResponse.ok(adminShopService.listReviewsForAdmin(isHidden, pageable)));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-reviews-visibility")
    @PatchMapping("/reviews/{reviewId}/visibility")
    public ResponseEntity<ApiResponse<ReviewResponse>> updateReviewVisibility(
            @PathVariable Long reviewId,
            @Valid @RequestBody AdminReviewVisibilityRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Review visibility updated",
                adminShopService.updateReviewVisibility(reviewId, request.isHidden())
        ));
    }

    // ==================== ANALYTICS ====================

    @RateLimit(limit = 60, windowSeconds = 60, name = "admin-shop-analytics")
    @GetMapping("/analytics/overview")
    public ResponseEntity<ApiResponse<ShopAnalyticsOverviewResponse>> getAnalyticsOverview(
            @RequestParam(defaultValue = "10") int lowStockThreshold
    ) {
        return ResponseEntity.ok(ApiResponse.ok(adminShopService.getAnalyticsOverview(lowStockThreshold)));
    }
}
