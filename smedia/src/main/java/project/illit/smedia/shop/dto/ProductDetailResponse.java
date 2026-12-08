package project.illit.smedia.shop.dto;

import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.shop.entity.Product;
import project.illit.smedia.shop.entity.ProductSku;
import project.illit.smedia.shop.service.ShopSlugUtil;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record ProductDetailResponse(
        Integer id,
        String name,
        String slug,
        String description,
        Integer fandomId,
        String fandomName,
        String fandomSlug,
        Integer basePrice,
        Integer minSkuPrice,
        Integer maxSkuPrice,
        int totalStock,
        boolean inStock,
        String thumbnailUrl,
        List<String> galleryUrls,
        String saleType,
        List<String> badges,
        Integer maxPerOrder,
        LocalDateTime preorderReleaseAt,
        BigDecimal avgRating,
        Integer reviewCount,
        Integer soldCount,
        Boolean isPublished,
        List<CategoryResponse> categories,
        List<ProductOptionResponse> options,
        List<ProductSkuResponse> skus,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static ProductDetailResponse from(
            Product product,
            List<ProductOptionResponse> options,
            List<ProductSku> activeSkus
    ) {
        List<ProductSku> skus = activeSkus != null ? activeSkus : List.of();
        ProductSummaryResponse summary = ProductSummaryResponse.from(product, skus);
        OfficialFandom fandom = product.getFandom();

        return new ProductDetailResponse(
                product.getId(),
                product.getName(),
                product.getSlug(),
                product.getDescription(),
                fandom != null ? fandom.getId() : null,
                fandom != null ? fandom.getName() : null,
                fandom != null ? ShopSlugUtil.toSlug(fandom.getName()) : null,
                product.getBasePrice(),
                summary.minSkuPrice(),
                summary.maxSkuPrice(),
                summary.totalStock(),
                summary.inStock(),
                product.getThumbnailUrl(),
                product.getGalleryUrls() != null ? product.getGalleryUrls() : List.of(),
                product.getSaleType(),
                product.getBadges() != null ? product.getBadges() : List.of(),
                product.getMaxPerOrder(),
                product.getPreorderReleaseAt(),
                product.getAvgRating(),
                product.getReviewCount(),
                product.getSoldCount(),
                product.getIsPublished(),
                summary.categories(),
                options != null ? options : List.of(),
                skus.stream().map(ProductSkuResponse::from).toList(),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }
}
