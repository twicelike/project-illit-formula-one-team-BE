package project.illit.smedia.shop.dto;

import project.illit.smedia.shop.entity.ProductSku;

import java.util.Map;

public record ProductSkuResponse(
        Integer id,
        String code,
        Integer price,
        Integer stock,
        Map<String, String> attributeCombination,
        String imageUrl,
        Boolean isActive
) {
    public static ProductSkuResponse from(ProductSku sku) {
        return new ProductSkuResponse(
                sku.getId(),
                sku.getCode(),
                sku.getPrice(),
                sku.getStock(),
                sku.getAttributeCombination() != null ? sku.getAttributeCombination() : Map.of(),
                sku.getImageUrl(),
                sku.getIsActive()
        );
    }
}
