package project.illit.smedia.shop.dto;

import project.illit.smedia.shop.entity.ProductOption;

import java.util.List;

public record ProductOptionResponse(
        Integer id,
        String name,
        Integer position,
        List<ProductValueResponse> values
) {
    public static ProductOptionResponse from(ProductOption option, List<ProductValueResponse> values) {
        return new ProductOptionResponse(
                option.getId(),
                option.getName(),
                option.getPosition(),
                values != null ? values : List.of()
        );
    }
}
