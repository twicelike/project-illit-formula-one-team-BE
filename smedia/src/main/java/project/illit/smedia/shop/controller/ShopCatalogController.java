package project.illit.smedia.shop.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import project.illit.smedia.common.dto.ApiResponse;
import project.illit.smedia.common.dto.PageResponse;
import project.illit.smedia.common.ratelimit.RateLimit;
import project.illit.smedia.shop.dto.CategoryResponse;
import project.illit.smedia.shop.dto.ProductDetailResponse;
import project.illit.smedia.shop.dto.ProductSummaryResponse;
import project.illit.smedia.shop.dto.ReviewResponse;
import project.illit.smedia.shop.dto.VoucherResponse;
import project.illit.smedia.shop.service.ProductReviewService;
import project.illit.smedia.shop.service.ShopCatalogService;
import project.illit.smedia.shop.service.VoucherService;

import java.util.List;

@RestController
@RequestMapping("/api/v1/shop")
@RequiredArgsConstructor
public class ShopCatalogController {

    private final ShopCatalogService catalogService;
    private final ProductReviewService reviewService;
    private final VoucherService voucherService;

    @RateLimit(limit = 120, windowSeconds = 60, name = "shop-categories")
    @GetMapping("/categories")
    public ResponseEntity<ApiResponse<List<CategoryResponse>>> listCategories() {
        return ResponseEntity.ok(ApiResponse.ok(catalogService.listActiveCategories()));
    }

    @RateLimit(limit = 120, windowSeconds = 60, name = "shop-products")
    @GetMapping("/products")
    public ResponseEntity<ApiResponse<PageResponse<ProductSummaryResponse>>> listProducts(
            @RequestParam(required = false) String fandomSlug,
            @RequestParam(required = false) Integer fandomId,
            @RequestParam(required = false) Integer categoryId,
            @RequestParam(required = false) String saleType,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean inStock,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        Pageable pageable = PageRequest.of(safePage, safeSize);
        return ResponseEntity.ok(ApiResponse.ok(
                catalogService.searchProducts(fandomSlug, fandomId, categoryId, saleType, q, inStock, sort, pageable)
        ));
    }

    @RateLimit(limit = 120, windowSeconds = 60, name = "shop-product-detail")
    @GetMapping("/products/{idOrSlug}")
    public ResponseEntity<ApiResponse<ProductDetailResponse>> getProductDetail(
            @PathVariable String idOrSlug
    ) {
        return ResponseEntity.ok(ApiResponse.ok(catalogService.getProductDetail(idOrSlug)));
    }

    @RateLimit(limit = 120, windowSeconds = 60, name = "shop-product-reviews")
    @GetMapping("/products/{productId}/reviews")
    public ResponseEntity<ApiResponse<PageResponse<ReviewResponse>>> listProductReviews(
            @PathVariable Integer productId,
            @RequestParam(required = false) Integer rating,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100));
        return ResponseEntity.ok(ApiResponse.ok(
                reviewService.listPublicProductReviews(productId, rating, pageable)
        ));
    }

    @RateLimit(limit = 60, windowSeconds = 60, name = "shop-vouchers-public")
    @GetMapping("/vouchers/public")
    public ResponseEntity<ApiResponse<List<VoucherResponse>>> listPublicVouchers(
            @RequestParam(required = false) Integer fandomId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(voucherService.listPublicVouchers(fandomId)));
    }
}
