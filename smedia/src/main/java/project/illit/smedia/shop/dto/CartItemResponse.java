package project.illit.smedia.shop.dto;

import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.shop.entity.CartItem;
import project.illit.smedia.shop.entity.Product;
import project.illit.smedia.shop.entity.ProductSku;

import java.util.Map;

public record CartItemResponse(
        Long id,
        Integer skuId,
        Integer productId,
        String productName,
        String productSlug,
        Integer fandomId,
        String fandomName,
        String skuCode,
        Map<String, String> attributeCombination,
        String thumbnailUrl,
        Integer unitPrice,
        Integer quantity,
        int subtotal,
        Integer stock,
        Integer maxPerOrder,
        String saleType,
        boolean available,
        String unavailableReason
) {
    public static CartItemResponse from(CartItem item) {
        ProductSku sku = item.getSku();
        Product product = sku != null ? sku.getProduct() : null;
        OfficialFandom fandom = product != null ? product.getFandom() : null;

        int unitPrice = sku != null && sku.getPrice() != null ? sku.getPrice() : 0;
        int qty = item.getQuantity() != null ? item.getQuantity() : 0;
        int stock = sku != null && sku.getStock() != null ? sku.getStock() : 0;

        String reason = null;
        if (sku == null || product == null || product.getDeletedAt() != null || !Boolean.TRUE.equals(product.getIsPublished())) {
            reason = "Product is no longer available";
        } else if (!Boolean.TRUE.equals(sku.getIsActive())) {
            reason = "Selected variant is no longer active";
        } else if (stock <= 0) {
            reason = "Out of stock";
        } else if (qty > stock) {
            reason = "Only " + stock + " left in stock";
        }

        String thumb = (sku != null && sku.getImageUrl() != null && !sku.getImageUrl().isBlank())
                ? sku.getImageUrl()
                : (product != null ? product.getThumbnailUrl() : null);

        return new CartItemResponse(
                item.getId(),
                sku != null ? sku.getId() : null,
                product != null ? product.getId() : null,
                product != null ? product.getName() : null,
                product != null ? product.getSlug() : null,
                fandom != null ? fandom.getId() : null,
                fandom != null ? fandom.getName() : null,
                sku != null ? sku.getCode() : null,
                sku != null && sku.getAttributeCombination() != null ? sku.getAttributeCombination() : Map.of(),
                thumb,
                unitPrice,
                qty,
                unitPrice * qty,
                stock,
                product != null ? product.getMaxPerOrder() : null,
                product != null ? product.getSaleType() : null,
                reason == null,
                reason
        );
    }
}
