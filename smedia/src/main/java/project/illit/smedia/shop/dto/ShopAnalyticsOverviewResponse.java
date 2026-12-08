package project.illit.smedia.shop.dto;

import java.util.List;
import java.util.Map;

public record ShopAnalyticsOverviewResponse(
        long totalRevenueCents,
        long totalOrders,
        Map<String, Long> orderCountsByStatus,
        List<TopSellingProductItem> topSellingProducts,
        List<LowStockSkuItem> lowStockSkus
) {
    public record TopSellingProductItem(
            Integer productId,
            String name,
            String slug,
            Integer basePrice,
            Integer soldCount,
            String thumbnailUrl
    ) {
    }

    public record LowStockSkuItem(
            Integer skuId,
            Integer productId,
            String productName,
            String skuCode,
            Integer stock,
            Integer price
    ) {
    }
}
