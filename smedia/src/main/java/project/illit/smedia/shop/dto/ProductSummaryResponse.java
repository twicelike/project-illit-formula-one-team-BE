package project.illit.smedia.shop.dto;

import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.shop.entity.Product;
import project.illit.smedia.shop.entity.ProductSku;
import project.illit.smedia.shop.service.ShopSlugUtil;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record ProductSummaryResponse(
        Integer id,
        String name,
        String slug,
        Integer fandomId,
        String fandomName,
        String fandomSlug,
        Integer basePrice,
        Integer minSkuPrice,
        Integer maxSkuPrice,
        int totalStock,
        boolean inStock,
        String thumbnailUrl,
        String saleType,
        List<String> badges,
        Integer maxPerOrder,
        LocalDateTime preorderReleaseAt,
        BigDecimal avgRating,
        Integer reviewCount,
        Integer soldCount,
        Boolean isPublished,
        List<CategoryResponse> categories,
        Integer defaultSkuId,
        int skuCount
) {
    public static ProductSummaryResponse from(Product product, List<ProductSku> activeSkus) {
        List<ProductSku> skus = activeSkus != null ? activeSkus : List.of();
        int totalStock = 0;
        Integer minPrice = null;
        Integer maxPrice = null;
        Integer defaultSkuId = null;

        for (ProductSku sku : skus) {
            int stock = sku.getStock() != null ? sku.getStock() : 0;
            totalStock += stock;
            if (sku.getPrice() != null) {
                minPrice = (minPrice == null) ? sku.getPrice() : Math.min(minPrice, sku.getPrice());
                maxPrice = (maxPrice == null) ? sku.getPrice() : Math.max(maxPrice, sku.getPrice());
            }
            if (defaultSkuId == null && stock > 0) {
                defaultSkuId = sku.getId();
            }
        }
        if (defaultSkuId == null && !skus.isEmpty()) {
            defaultSkuId = skus.get(0).getId();
        }
        if (minPrice == null) {
            minPrice = product.getBasePrice();
        }
        if (maxPrice == null) {
            maxPrice = product.getBasePrice();
        }

        OfficialFandom fandom = product.getFandom();
        List<CategoryResponse> categoryDtos = product.getCategories() != null
                ? product.getCategories().stream().map(CategoryResponse::from).toList()
                : List.of();

        return new ProductSummaryResponse(
                product.getId(),
                product.getName(),
                product.getSlug(),
                fandom != null ? fandom.getId() : null,
                fandom != null ? fandom.getName() : null,
                fandom != null ? ShopSlugUtil.toSlug(fandom.getName()) : null,
                product.getBasePrice(),
                minPrice,
                maxPrice,
                totalStock,
                totalStock > 0,
                product.getThumbnailUrl(),
                product.getSaleType(),
                product.getBadges() != null ? product.getBadges() : List.of(),
                product.getMaxPerOrder(),
                product.getPreorderReleaseAt(),
                product.getAvgRating(),
                product.getReviewCount(),
                product.getSoldCount(),
                product.getIsPublished(),
                categoryDtos,
                defaultSkuId,
                skus.size()
        );
    }
}
