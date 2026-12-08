package project.illit.smedia.shop.dto;

import project.illit.smedia.shop.entity.OrderItem;

import java.util.Map;

public record OrderItemResponse(
        Long id,
        Integer skuId,
        Integer productId,
        String productName,
        String skuCode,
        Map<String, String> skuAttributesSnapshot,
        String thumbnailUrl,
        Integer quantity,
        Integer unitPrice,
        Integer subtotal,
        boolean reviewed
) {
    public static OrderItemResponse from(OrderItem item, boolean reviewed) {
        return new OrderItemResponse(
                item.getId(),
                item.getSku() != null ? item.getSku().getId() : null,
                item.getProduct() != null ? item.getProduct().getId() : null,
                item.getProductName(),
                item.getSkuCode(),
                item.getSkuAttributesSnapshot() != null ? item.getSkuAttributesSnapshot() : Map.of(),
                item.getThumbnailUrl(),
                item.getQuantity(),
                item.getUnitPrice(),
                item.getSubtotal(),
                reviewed
        );
    }
}
